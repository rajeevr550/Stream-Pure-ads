package com.example.data

import androidx.annotation.DrawableRes
import com.example.R

enum class StreamCategory(val label: String) {
    ALL("All"),
    TRENDING("Trending"),
    MUSIC("Music"),
    LOFI("Lo-Fi & Chill"),
    TECH("Tech"),
    PODCASTS("Podcasts"),
    AD_FREE_AUDIO("Ad-Free Audio");

    companion object {
        val selectableCategories = entries.filter { it != ALL && it != AD_FREE_AUDIO }

        fun fromLabel(label: String): StreamCategory =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: MUSIC
    }
}

enum class AppThemeMode(val label: String, val subtitle: String) {
    AMOLED("AMOLED Pitch Black", "True #000000 OLED contrast & battery saver"),
    DARK_SLATE("Dark Slate", "Rich deep-slate cinema studio theme"),
    CLEAN_LIGHT("Clean Light", "Crisp editorial daylight interface");

    companion object {
        fun fromName(name: String?): AppThemeMode =
            entries.firstOrNull { it.name == name } ?: AMOLED
    }
}

enum class EqualizerPreset(val label: String, val subtitle: String) {
    NORMAL("Normal", "Balanced studio flat response"),
    BASS_BOOST("Bass Boost", "Deep sub-bass & warm low-end punch"),
    VOCAL_CLEAR("Vocal Clear", "Crisp voice presence for podcasts & vocals");

    companion object {
        fun fromName(name: String?): EqualizerPreset =
            entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

enum class ArtworkPreset(@DrawableRes val drawableRes: Int) {
    LOFI(R.drawable.img_stream_lofi_1796816007077),
    NATURE(R.drawable.img_stream_nature_1796816007570),
    SYNTH(R.drawable.img_stream_synth_1796816007031),
    TECH(R.drawable.img_stream_tech_1796816007974);

    companion object {
        fun fromName(name: String?): ArtworkPreset =
            entries.firstOrNull { it.name == name } ?: SYNTH

        fun forCategory(category: StreamCategory): ArtworkPreset = when (category) {
            StreamCategory.LOFI -> LOFI
            StreamCategory.TRENDING -> NATURE
            StreamCategory.MUSIC, StreamCategory.AD_FREE_AUDIO -> SYNTH
            StreamCategory.TECH, StreamCategory.PODCASTS -> TECH
            StreamCategory.ALL -> SYNTH
        }
    }
}

data class UserSettings(
    val backgroundPlayback: Boolean = true,
    val autoplayNext: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoLoopTrack: Boolean = false,
    val audioOnlyDataSaver: Boolean = false,
    val equalizerPreset: EqualizerPreset = EqualizerPreset.NORMAL,
    val sponsorSkipSimulation: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.AMOLED,
    val watchHistoryEnabled: Boolean = true
)

val PlaybackSpeedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
val DefaultSpeedSettingsOptions = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
val SleepTimerOptionsMinutes = listOf(0, 15, 30, 45, 60)
