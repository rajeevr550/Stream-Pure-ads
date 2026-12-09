package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "streams")
data class StreamEntity(
    @PrimaryKey val id: String,
    val title: String,
    val channelName: String,
    val channelColorHex: Long,
    val streamUrl: String,
    val category: String,
    val durationLabel: String,
    val durationSeconds: Long,
    val viewsLabel: String,
    val description: String,
    val artworkPreset: String,
    val thumbnailUrl: String = "",
    val isAudioNative: Boolean = false,
    val isLiked: Boolean = false,
    val isSavedToPlaylist: Boolean = false,
    val isCustom: Boolean = false,
    val lastPlayedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val introSkipStartSec: Int = 5,
    val introSkipEndSec: Int = 14,
    val isYouTube: Boolean = false,
    val youtubeVideoId: String = ""
) {
    val artwork: ArtworkPreset
        get() = ArtworkPreset.fromName(artworkPreset)

    val streamFormatBadge: String
        get() = when {
            isYouTube -> "YouTube"
            streamUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
            streamUrl.contains(".mp3", ignoreCase = true) || isAudioNative -> "MP3"
            streamUrl.contains(".webm", ignoreCase = true) -> "WebM"
            else -> "HD MP4"
        }
}
