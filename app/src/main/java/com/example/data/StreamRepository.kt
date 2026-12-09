package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.UUID

class StreamRepository(private val streamDao: StreamDao) {

    val allStreams: Flow<List<StreamEntity>> = streamDao.getAllStreams()
    val savedStreams: Flow<List<StreamEntity>> = streamDao.getSavedStreams()
    val likedStreams: Flow<List<StreamEntity>> = streamDao.getLikedStreams()
    val watchHistory: Flow<List<StreamEntity>> = streamDao.getWatchHistory()

    suspend fun ensureSeeded() {
        if (streamDao.getStreamCount() == 0) {
            streamDao.insertAll(CuratedStreams.defaultCatalog())
        }
    }

    suspend fun toggleLiked(id: String) {
        streamDao.toggleLiked(id)
    }

    suspend fun toggleSaved(id: String) {
        streamDao.toggleSaved(id)
    }

    suspend fun recordWatchHistory(id: String) {
        streamDao.updateLastPlayedAt(id, System.currentTimeMillis())
    }

    suspend fun clearWatchHistory() {
        streamDao.clearWatchHistory()
    }

    suspend fun deleteCustomStream(id: String) {
        streamDao.deleteCustomStream(id)
    }

    suspend fun upsertStream(stream: StreamEntity) {
        streamDao.insertStream(stream)
    }

    suspend fun addCustomStream(
        title: String,
        streamUrl: String,
        category: StreamCategory,
        channelName: String = "My Custom Library",
        youtubeVideoId: String? = null
    ): StreamEntity {
        val cleanUrl = streamUrl.trim()
        val isYt = !youtubeVideoId.isNullOrBlank()
        val isAudio = !isYt && (cleanUrl.endsWith(".mp3", ignoreCase = true) ||
            cleanUrl.endsWith(".aac", ignoreCase = true) ||
            cleanUrl.endsWith(".ogg", ignoreCase = true) ||
            cleanUrl.endsWith(".flac", ignoreCase = true) ||
            cleanUrl.endsWith(".wav", ignoreCase = true))
        val palette = listOf(0xFFFF2D55, 0xFF00E5CC, 0xFF7C3AED, 0xFFF59E0B, 0xFF3B82F6)
        val entity = StreamEntity(
            id = if (isYt) "yt_$youtubeVideoId" else "custom_${UUID.randomUUID()}",
            title = title.trim().ifEmpty { if (isYt) "YouTube Video" else "Custom Stream" },
            channelName = channelName.trim().ifEmpty { if (isYt) "YouTube" else "My Custom Library" },
            channelColorHex = if (isYt) 0xFFFF0033 else palette.random(),
            streamUrl = if (isYt) "https://www.youtube.com/watch?v=$youtubeVideoId" else cleanUrl,
            category = category.label,
            durationLabel = when {
                isYt -> "YouTube"
                cleanUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                else -> "Stream"
            },
            durationSeconds = 0L,
            viewsLabel = if (isYt) "YouTube video" else "Custom stream",
            description = if (isYt) {
                "Streaming via official YouTube player inside StreamPure."
            } else {
                "Added directly to your ad-free StreamPure library."
            },
            artworkPreset = ArtworkPreset.forCategory(category).name,
            thumbnailUrl = if (isYt) "https://i.ytimg.com/vi/$youtubeVideoId/hqdefault.jpg" else "",
            isAudioNative = isAudio,
            isSavedToPlaylist = true,
            isCustom = true,
            createdAt = System.currentTimeMillis(),
            introSkipStartSec = 0,
            introSkipEndSec = 0,
            isYouTube = isYt,
            youtubeVideoId = youtubeVideoId.orEmpty()
        )
        streamDao.insertStream(entity)
        return entity
    }
}

object CuratedStreams {
    fun defaultCatalog(): List<StreamEntity> = listOf(
        StreamEntity(
            id = "stream_mux_hls",
            title = "Adaptive 4K Cinema — Open HLS Showcase",
            channelName = "Mux Open Media",
            channelColorHex = 0xFFFF2D55,
            streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            category = StreamCategory.TRENDING.label,
            durationLabel = "10:34",
            durationSeconds = 634L,
            viewsLabel = "2.4M views",
            description = "Adaptive bitrate HLS (.m3u8) demonstration stream powered by Blender Open Movie footage. Seamlessly switches to audio-only mode to save bandwidth.",
            artworkPreset = ArtworkPreset.NATURE.name,
            createdAt = 1001L,
            introSkipStartSec = 6,
            introSkipEndSec = 15
        ),
        StreamEntity(
            id = "stream_lofi_midnight",
            title = "Midnight Rain in Shibuya — 24/7 Chill Lo-Fi Beats",
            channelName = "Velvet Tape Studio",
            channelColorHex = 0xFF00E5CC,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
            category = StreamCategory.LOFI.label,
            durationLabel = "6:12",
            durationSeconds = 372L,
            viewsLabel = "4.8M plays",
            description = "Warm analog lo-fi chords and vinyl crackle designed for deep focus, coding sessions, and background screen-off listening.",
            artworkPreset = ArtworkPreset.LOFI.name,
            isAudioNative = true,
            isSavedToPlaylist = true,
            createdAt = 1002L,
            introSkipStartSec = 4,
            introSkipEndSec = 10
        ),
        StreamEntity(
            id = "stream_synth_horizon",
            title = "Prism Pulse — Live Electronic Synthwave Session",
            channelName = "Neon Acoustics",
            channelColorHex = 0xFF8B5CF6,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
            category = StreamCategory.MUSIC.label,
            durationLabel = "7:05",
            durationSeconds = 425L,
            viewsLabel = "1.9M plays",
            description = "Driving analog basslines and shimmering arpeggios engineered to shine with Bass Boost EQ enabled.",
            artworkPreset = ArtworkPreset.SYNTH.name,
            isAudioNative = true,
            createdAt = 1003L,
            introSkipStartSec = 5,
            introSkipEndSec = 12
        ),
        StreamEntity(
            id = "stream_big_buck_bunny",
            title = "Big Buck Bunny — 1080p Open Cinema Feature",
            channelName = "Blender Foundation",
            channelColorHex = 0xFFF59E0B,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            category = StreamCategory.TRENDING.label,
            durationLabel = "9:56",
            durationSeconds = 596L,
            viewsLabel = "18.2M views",
            description = "Iconic royalty-free HD animated film showcasing vibrant visuals and crisp multi-channel soundtrack, ad-free.",
            artworkPreset = ArtworkPreset.NATURE.name,
            isLiked = true,
            createdAt = 1004L,
            introSkipStartSec = 8,
            introSkipEndSec = 18
        ),
        StreamEntity(
            id = "stream_tears_of_steel",
            title = "Tears of Steel — Sci-Fi VFX Breakdown & Film",
            channelName = "Mango Open Studio",
            channelColorHex = 0xFF06B6D4,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            category = StreamCategory.TECH.label,
            durationLabel = "12:14",
            durationSeconds = 734L,
            viewsLabel = "6.1M views",
            description = "Open-source sci-fi live-action and CGI film produced in Amsterdam with open visual effects pipelines.",
            artworkPreset = ArtworkPreset.TECH.name,
            createdAt = 1005L,
            introSkipStartSec = 6,
            introSkipEndSec = 15
        ),
        StreamEntity(
            id = "stream_podcast_audio_arch",
            title = "Acoustic Engineering & Lossless Streaming — Ep. 42",
            channelName = "Signal Path Podcast",
            channelColorHex = 0xFF10B981,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-8.mp3",
            category = StreamCategory.PODCASTS.label,
            durationLabel = "5:25",
            durationSeconds = 325L,
            viewsLabel = "410K listens",
            description = "Deep dive into adaptive HLS streaming, psychoacoustics, and building distraction-free listening workflows. Try Vocal Clear EQ.",
            artworkPreset = ArtworkPreset.TECH.name,
            isAudioNative = true,
            createdAt = 1006L,
            introSkipStartSec = 5,
            introSkipEndSec = 13
        ),
        StreamEntity(
            id = "stream_sintel",
            title = "Sintel — Cinematic Fantasy Short Film (HD)",
            channelName = "Durian Cinema",
            channelColorHex = 0xFFEF4444,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            category = StreamCategory.TRENDING.label,
            durationLabel = "14:48",
            durationSeconds = 888L,
            viewsLabel = "11.5M views",
            description = "An atmospheric open cinema journey accompanied by a sweeping orchestral score ideal for background listening.",
            artworkPreset = ArtworkPreset.SYNTH.name,
            createdAt = 1007L,
            introSkipStartSec = 7,
            introSkipEndSec = 16
        ),
        StreamEntity(
            id = "stream_elephants_dream",
            title = "Elephants Dream — Surreal Mechanical Architecture",
            channelName = "Orange Project",
            channelColorHex = 0xFF3B82F6,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            category = StreamCategory.TECH.label,
            durationLabel = "10:53",
            durationSeconds = 653L,
            viewsLabel = "3.4M views",
            description = "The world's first open-source 3D animated short exploring an infinite surreal machine.",
            artworkPreset = ArtworkPreset.TECH.name,
            createdAt = 1008L,
            introSkipStartSec = 6,
            introSkipEndSec = 14
        ),
        StreamEntity(
            id = "stream_alpine_escapes",
            title = "Nordic Fjord Sunrise — Ambient Visual Escape",
            channelName = "Horizon 4K",
            channelColorHex = 0xFF14B8A6,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            category = StreamCategory.LOFI.label,
            durationLabel = "0:15",
            durationSeconds = 15L,
            viewsLabel = "920K views",
            description = "Crisp looping scenic ambient showcase. Toggle Auto-Loop for an endless calm visual backdrop.",
            artworkPreset = ArtworkPreset.NATURE.name,
            createdAt = 1009L,
            introSkipStartSec = 0,
            introSkipEndSec = 0
        ),
        StreamEntity(
            id = "stream_midnight_session",
            title = "After Hours Analog Groove — Deep Focus Mix",
            channelName = "Tokyo Drift Audio",
            channelColorHex = 0xFFEC4899,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
            category = StreamCategory.MUSIC.label,
            durationLabel = "5:02",
            durationSeconds = 302L,
            viewsLabel = "1.2M plays",
            description = "Smooth nocturnal electronic instrumentals tailored for screen-off background playback and late-night work.",
            artworkPreset = ArtworkPreset.LOFI.name,
            isAudioNative = true,
            createdAt = 1010L,
            introSkipStartSec = 5,
            introSkipEndSec = 11
        )
    )
}
