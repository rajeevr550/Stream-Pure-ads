package com.example.youtube

import android.net.Uri
import kotlin.math.roundToInt

object YouTubeUrlParser {

    private val VALID_VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    private val ALLOWED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtu.be",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com"
    )

    fun isValidVideoId(videoId: String?): Boolean {
        return videoId != null && VALID_VIDEO_ID_REGEX.matches(videoId)
    }

    /**
     * Strictly parses official YouTube URLs and returns a validated 11-character video ID,
     * or null if the URL is not a valid YouTube video URL.
     */
    fun extractVideoId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") return null

        val host = uri.host?.lowercase() ?: return null
        if (host !in ALLOWED_HOSTS) return null

        val candidate: String? = when {
            host.endsWith("youtu.be") -> uri.pathSegments.firstOrNull()
            uri.path?.startsWith("/watch") == true -> uri.getQueryParameter("v")
            uri.path?.startsWith("/shorts/") == true -> uri.pathSegments.getOrNull(1)
            uri.path?.startsWith("/embed/") == true -> uri.pathSegments.getOrNull(1)
            uri.path?.startsWith("/live/") == true -> uri.pathSegments.getOrNull(1)
            else -> uri.getQueryParameter("v")
        }

        return candidate?.takeIf { isValidVideoId(it) }
    }

    /**
     * Scans arbitrary shared or clipboard text (e.g. "Watch this https://youtu.be/abc12345678")
     * and returns the first strictly validated 11-character YouTube video ID, or null.
     */
    fun extractVideoIdFromText(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        extractVideoId(rawText)?.let { return it }
        val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        for (match in urlRegex.findAll(rawText)) {
            val cleaned = match.value.trimEnd('.', ',', ')', ']', ';', '!', '?')
            extractVideoId(cleaned)?.let { return it }
        }
        return null
    }

    fun buildWatchUrl(videoId: String): String {
        require(isValidVideoId(videoId)) { "Invalid YouTube video ID" }
        return "https://www.youtube.com/watch?v=$videoId"
    }

    fun buildEmbedUrl(videoId: String): String {
        require(isValidVideoId(videoId)) { "Invalid YouTube video ID" }
        return "https://www.youtube-nocookie.com/embed/$videoId?playsinline=1&rel=0&modestbranding=1&autoplay=1"
    }

    fun buildThumbnailUrl(videoId: String): String {
        require(isValidVideoId(videoId)) { "Invalid YouTube video ID" }
        return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    /**
     * Parses ISO-8601 YouTube durations such as "PT1H2M10S", "PT4M13S", "PT45S".
     */
    fun parseIsoDurationToLabelAndSeconds(iso: String?): Pair<String, Long> {
        if (iso.isNullOrBlank()) return "YouTube" to 0L
        val match = Regex("^PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$").matchEntire(iso)
            ?: return "YouTube" to 0L
        val hours = match.groupValues[1].toLongOrNull() ?: 0L
        val minutes = match.groupValues[2].toLongOrNull() ?: 0L
        val seconds = match.groupValues[3].toLongOrNull() ?: 0L
        val totalSec = hours * 3600L + minutes * 60L + seconds
        val label = if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
        return label to totalSec
    }

    fun formatViewCount(rawCount: String?): String {
        val count = rawCount?.toLongOrNull() ?: return "YouTube"
        return when {
            count >= 1_000_000_000L -> "${((count / 100_000_000.0).roundToInt() / 10.0)}B views"
            count >= 1_000_000L -> "${((count / 100_000.0).roundToInt() / 10.0)}M views"
            count >= 1_000L -> "${((count / 100.0).roundToInt() / 10.0)}K views"
            else -> "$count views"
        }
    }
}
