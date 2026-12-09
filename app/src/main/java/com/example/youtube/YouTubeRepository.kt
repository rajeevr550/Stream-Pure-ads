package com.example.youtube

import android.net.Uri
import com.example.BuildConfig
import com.example.data.ArtworkPreset
import com.example.data.StreamCategory
import com.example.data.StreamEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

sealed class YouTubeFeedResult {
    data class Success(val videos: List<StreamEntity>) : YouTubeFeedResult()
    data class Error(val message: String) : YouTubeFeedResult()
}

private data class CachedFeed(
    val videos: List<StreamEntity>,
    val cachedAtMs: Long
)

class YouTubeRepository {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    // Intentionally omit HTTP URL/body logging so API keys are never written to Logcat.
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
        .followRedirects(true)
        .build()

    private val feedCache = ConcurrentHashMap<String, CachedFeed>()
    private val suggestionCache = ConcurrentHashMap<String, List<String>>()
    private val cacheTtlMs = 5L * 60L * 1000L

    private fun readFreshCache(key: String): List<StreamEntity>? {
        val entry = feedCache[key] ?: return null
        return if (System.currentTimeMillis() - entry.cachedAtMs <= cacheTtlMs) {
            entry.videos
        } else {
            feedCache.remove(key)
            null
        }
    }

    private fun writeCache(key: String, videos: List<StreamEntity>) {
        if (videos.isNotEmpty()) {
            feedCache[key] = CachedFeed(videos, System.currentTimeMillis())
        }
    }

    private val dataApi: YouTubeDataApiService = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(YouTubeDataApiService::class.java)

    private val oEmbedApi: YouTubeOEmbedApiService = Retrofit.Builder()
        .baseUrl("https://www.youtube.com/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(YouTubeOEmbedApiService::class.java)

    fun isApiKeyConfigured(): Boolean {
        val key = BuildConfig.YOUTUBE_API_KEY.trim()
        return key.isNotEmpty() && key != "MY_YOUTUBE_API_KEY"
    }

    suspend fun fetchCategoryFeed(
        category: StreamCategory,
        forceRefresh: Boolean = false
    ): YouTubeFeedResult {
        if (category == StreamCategory.AD_FREE_AUDIO) {
            return YouTubeFeedResult.Success(emptyList())
        }
        val cacheKey = "cat:${category.name}"
        if (!forceRefresh) {
            readFreshCache(cacheKey)?.let { return YouTubeFeedResult.Success(it) }
        }
        if (isApiKeyConfigured()) {
            val apiResult = fetchCategoryViaDataApi(category)
            if (apiResult is YouTubeFeedResult.Success && apiResult.videos.isNotEmpty()) {
                writeCache(cacheKey, apiResult.videos)
                return apiResult
            }
        }
        val query = when (category) {
            StreamCategory.ALL, StreamCategory.TRENDING -> "trending music videos 2026"
            StreamCategory.MUSIC -> "latest hit songs official music video"
            StreamCategory.LOFI -> "lofi hip hop chill beats mix"
            StreamCategory.TECH -> "latest tech review smartphones ai"
            StreamCategory.PODCASTS -> "popular podcast full episode"
            StreamCategory.AD_FREE_AUDIO -> return YouTubeFeedResult.Success(emptyList())
        }
        val result = fetchPublicYouTubeSearch(query, category)
        if (result is YouTubeFeedResult.Success) {
            writeCache(cacheKey, result.videos)
        }
        return result
    }

    suspend fun searchYouTube(
        query: String,
        category: StreamCategory = StreamCategory.ALL,
        forceRefresh: Boolean = false
    ): YouTubeFeedResult {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return fetchCategoryFeed(category, forceRefresh)

        val cacheKey = "q:${cleanQuery.lowercase()}:${category.name}"
        if (!forceRefresh) {
            readFreshCache(cacheKey)?.let { return YouTubeFeedResult.Success(it) }
        }
        if (isApiKeyConfigured()) {
            val apiResult = searchViaDataApi(cleanQuery, category)
            if (apiResult is YouTubeFeedResult.Success && apiResult.videos.isNotEmpty()) {
                writeCache(cacheKey, apiResult.videos)
                return apiResult
            }
        }
        val result = fetchPublicYouTubeSearch(cleanQuery, category)
        if (result is YouTubeFeedResult.Success) {
            writeCache(cacheKey, result.videos)
        }
        return result
    }

    suspend fun resolveYouTubeLinkMetadata(rawUrl: String): Pair<String, String>? {
        val videoId = YouTubeUrlParser.extractVideoId(rawUrl) ?: return null
        val watchUrl = YouTubeUrlParser.buildWatchUrl(videoId)
        return runCatching {
            val resp = oEmbedApi.fetchOEmbed(watchUrl = watchUrl)
            val title = resp.title?.trim().orEmpty()
            val author = resp.author_name?.trim().orEmpty()
            if (title.isNotEmpty()) title to author else null
        }.getOrNull()
    }

    // --- Official YouTube Data API v3 Path (used automatically when YOUTUBE_API_KEY is configured) ---

    private suspend fun fetchCategoryViaDataApi(category: StreamCategory): YouTubeFeedResult {
        val key = BuildConfig.YOUTUBE_API_KEY.trim()
        return runCatching {
            val items = when (category) {
                StreamCategory.ALL, StreamCategory.TRENDING -> {
                    dataApi.getPopularVideos(apiKey = key).items
                }
                StreamCategory.MUSIC -> {
                    dataApi.getPopularVideos(videoCategoryId = "10", apiKey = key).items
                }
                StreamCategory.TECH -> {
                    dataApi.getPopularVideos(videoCategoryId = "28", apiKey = key).items
                }
                StreamCategory.LOFI -> {
                    searchAndHydrate("lofi hip hop beats chill study", key)
                }
                StreamCategory.PODCASTS -> {
                    searchAndHydrate("tech science podcast full episode", key)
                }
                StreamCategory.AD_FREE_AUDIO -> emptyList()
            }
            YouTubeFeedResult.Success(items.mapNotNull { mapApiVideoItem(it, category) })
        }.getOrElse { ex ->
            YouTubeFeedResult.Error(friendlyError(ex))
        }
    }

    private suspend fun searchViaDataApi(
        query: String,
        category: StreamCategory
    ): YouTubeFeedResult {
        val key = BuildConfig.YOUTUBE_API_KEY.trim()
        return runCatching {
            val hydrated = searchAndHydrate(query, key)
            YouTubeFeedResult.Success(hydrated.mapNotNull { mapApiVideoItem(it, category) })
        }.getOrElse { ex ->
            YouTubeFeedResult.Error(friendlyError(ex))
        }
    }

    private suspend fun searchAndHydrate(query: String, apiKey: String): List<YouTubeVideoItem> {
        val searchResult = dataApi.searchVideos(query = query, apiKey = apiKey)
        val ids = searchResult.items
            .mapNotNull { it.id?.videoId }
            .filter { YouTubeUrlParser.isValidVideoId(it) }
            .distinct()
        if (ids.isEmpty()) return emptyList()
        return dataApi.getVideosByIds(ids = ids.joinToString(","), apiKey = apiKey).items
    }

    private fun mapApiVideoItem(item: YouTubeVideoItem, category: StreamCategory): StreamEntity? {
        if (!YouTubeUrlParser.isValidVideoId(item.id)) return null
        val snippet = item.snippet ?: return null
        val (durationLabel, durationSec) = YouTubeUrlParser.parseIsoDurationToLabelAndSeconds(
            item.contentDetails?.duration
        )
        val viewsLabel = YouTubeUrlParser.formatViewCount(item.statistics?.viewCount)
        val thumb = safeYouTubeThumbnail(snippet.thumbnails?.bestUrl(), item.id)
        return createYouTubeStreamEntity(
            videoId = item.id,
            title = snippet.title,
            channelName = snippet.channelTitle,
            durationLabel = durationLabel,
            durationSeconds = durationSec,
            viewsLabel = viewsLabel,
            description = snippet.description,
            thumbnailUrl = thumb,
            category = category
        )
    }

    // --- Instant Native Public YouTube Search Discovery (works out-of-the-box with zero API key) ---

    private suspend fun fetchPublicYouTubeSearch(
        query: String,
        category: StreamCategory
    ): YouTubeFeedResult = withContext(Dispatchers.IO) {
        runCatching {
            val searchUrl = Uri.Builder()
                .scheme("https")
                .authority("www.youtube.com")
                .appendPath("results")
                .appendQueryParameter("search_query", query)
                .appendQueryParameter("hl", "en")
                .build()
                .toString()

            val request = Request.Builder()
                .url(searchUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                )
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "CONSENT=YES+cb.20240101-01-p0.en+FX+001")
                .build()

            val html = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext YouTubeFeedResult.Error("YouTube returned HTTP ${response.code}. Please try again.")
                }
                response.body?.string().orEmpty()
            }

            val jsonString = extractBalancedJson(html, "var ytInitialData = ")
                ?: extractBalancedJson(html, "window[\"ytInitialData\"] = ")
                ?: extractBalancedJson(html, "ytInitialData = ")
                ?: return@withContext YouTubeFeedResult.Error("Could not parse YouTube search results right now. Tap Retry.")

            val root = JSONObject(jsonString)
            val collected = LinkedHashMap<String, StreamEntity>()
            collectVideoRenderers(root, category, collected, maxItems = 24)
            YouTubeFeedResult.Success(collected.values.toList())
        }.getOrElse { ex ->
            YouTubeFeedResult.Error(friendlyError(ex))
        }
    }

    private fun extractBalancedJson(source: String, marker: String): String? {
        val markerIdx = source.indexOf(marker)
        if (markerIdx == -1) return null
        val startIdx = source.indexOf('{', markerIdx + marker.length)
        if (startIdx == -1) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIdx until source.length) {
            val c = source[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return source.substring(startIdx, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun collectVideoRenderers(
        node: Any?,
        category: StreamCategory,
        out: MutableMap<String, StreamEntity>,
        maxItems: Int
    ) {
        if (node == null || out.size >= maxItems) return
        when (node) {
            is JSONObject -> {
                if (node.has("videoRenderer")) {
                    val renderer = node.optJSONObject("videoRenderer")
                    if (renderer != null) {
                        parseVideoRenderer(renderer, category)?.let { entity ->
                            out.putIfAbsent(entity.youtubeVideoId, entity)
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < maxItems) {
                    val key = keys.next()
                    if (key != "videoRenderer") {
                        collectVideoRenderers(node.opt(key), category, out, maxItems)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= maxItems) break
                    collectVideoRenderers(node.opt(i), category, out, maxItems)
                }
            }
        }
    }

    private fun parseVideoRenderer(
        renderer: JSONObject,
        category: StreamCategory
    ): StreamEntity? {
        val videoId = renderer.optString("videoId", "").trim()
        if (!YouTubeUrlParser.isValidVideoId(videoId)) return null

        val title = readRunsOrSimpleText(renderer.optJSONObject("title")).ifBlank { return null }
        val channelName = readRunsOrSimpleText(renderer.optJSONObject("ownerText"))
            .ifBlank { readRunsOrSimpleText(renderer.optJSONObject("longBylineText")) }
            .ifBlank { "YouTube" }
        val durationLabel = readRunsOrSimpleText(renderer.optJSONObject("lengthText"))
            .ifBlank { "LIVE" }
        val viewsLabel = readRunsOrSimpleText(renderer.optJSONObject("shortViewCountText"))
            .ifBlank { readRunsOrSimpleText(renderer.optJSONObject("viewCountText")) }
            .ifBlank { "YouTube" }

        val thumbsArray = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val rawThumbUrl = if (thumbsArray != null && thumbsArray.length() > 0) {
            thumbsArray.optJSONObject(thumbsArray.length() - 1)?.optString("url")
        } else null
        val safeThumb = safeYouTubeThumbnail(rawThumbUrl, videoId)

        return createYouTubeStreamEntity(
            videoId = videoId,
            title = title,
            channelName = channelName,
            durationLabel = durationLabel,
            durationSeconds = parseDurationLabelToSeconds(durationLabel),
            viewsLabel = viewsLabel,
            description = "Streaming via official YouTube player inside StreamPure.",
            thumbnailUrl = safeThumb,
            category = category
        )
    }

    private fun readRunsOrSimpleText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "").trim()
        if (simple.isNotEmpty()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            val text = runs.optJSONObject(i)?.optString("text", "").orEmpty()
            sb.append(text)
        }
        return sb.toString().trim()
    }

    private fun parseDurationLabelToSeconds(label: String): Long {
        val parts = label.split(":").mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            2 -> parts[0] * 60L + parts[1]
            1 -> parts[0]
            else -> 0L
        }
    }

    private fun safeYouTubeThumbnail(rawUrl: String?, videoId: String): String {
        val cleaned = rawUrl?.trim().orEmpty()
        if (cleaned.startsWith("https://i.ytimg.com/") || cleaned.startsWith("https://i9.ytimg.com/")) {
            return cleaned
        }
        return YouTubeUrlParser.buildThumbnailUrl(videoId)
    }

    private fun createYouTubeStreamEntity(
        videoId: String,
        title: String,
        channelName: String,
        durationLabel: String,
        durationSeconds: Long,
        viewsLabel: String,
        description: String,
        thumbnailUrl: String,
        category: StreamCategory
    ): StreamEntity {
        val palette = listOf(0xFFFF0033, 0xFFFF2D55, 0xFF00E5CC, 0xFF7C3AED, 0xFFF59E0B, 0xFF3B82F6)
        val color = palette[abs(channelName.hashCode()) % palette.size]
        return StreamEntity(
            id = "yt_$videoId",
            title = title.ifBlank { "YouTube Video" },
            channelName = channelName.ifBlank { "YouTube" },
            channelColorHex = color,
            streamUrl = YouTubeUrlParser.buildWatchUrl(videoId),
            category = if (category == StreamCategory.ALL) StreamCategory.TRENDING.label else category.label,
            durationLabel = durationLabel,
            durationSeconds = durationSeconds,
            viewsLabel = viewsLabel,
            description = description.ifBlank { "Streaming via official YouTube player inside StreamPure." },
            artworkPreset = ArtworkPreset.forCategory(category).name,
            thumbnailUrl = thumbnailUrl,
            isAudioNative = false,
            isYouTube = true,
            youtubeVideoId = videoId,
            introSkipStartSec = 0,
            introSkipEndSec = 0
        )
    }

    /**
     * Fetches live YouTube autocomplete search suggestions in ~50ms with in-memory caching.
     */
    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val cacheKey = clean.lowercase()
        suggestionCache[cacheKey]?.let { return@withContext it }

        runCatching {
            val suggestUrl = Uri.Builder()
                .scheme("https")
                .authority("suggestqueries.google.com")
                .appendPath("complete")
                .appendPath("search")
                .appendQueryParameter("client", "firefox")
                .appendQueryParameter("ds", "yt")
                .appendQueryParameter("q", clean)
                .build()
                .toString()

            val request = Request.Builder()
                .url(suggestUrl)
                .header("Accept", "application/json")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            val body = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                response.body?.string().orEmpty()
            }

            val rootArray = JSONArray(body)
            val suggestionsArray = rootArray.optJSONArray(1) ?: return@withContext emptyList()
            val results = buildList {
                for (i in 0 until suggestionsArray.length()) {
                    val item = suggestionsArray.optString(i, "").trim()
                    if (item.isNotEmpty() && !contains(item)) {
                        add(item)
                    }
                    if (size >= 8) break
                }
            }
            if (results.isNotEmpty()) {
                suggestionCache[cacheKey] = results
            }
            results
        }.getOrDefault(emptyList())
    }

    private fun friendlyError(ex: Throwable): String {
        val msg = ex.message.orEmpty()
        return when {
            msg.contains("403") -> "YouTube API quota limit reached. Retrying with public catalog…"
            msg.contains("Unable to resolve host", ignoreCase = true) -> "No internet connection. Check your network and try again."
            else -> "Could not load YouTube right now. Tap Retry."
        }
    }
}
