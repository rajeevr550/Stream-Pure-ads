package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "streampure_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val DEFAULT_SPEED = floatPreferencesKey("default_playback_speed")
        val AUTO_LOOP = booleanPreferencesKey("auto_loop_track")
        val AUDIO_ONLY_SAVER = booleanPreferencesKey("audio_only_data_saver")
        val EQ_PRESET = stringPreferencesKey("equalizer_preset")
        val SPONSOR_SKIP = booleanPreferencesKey("sponsor_skip_simulation")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WATCH_HISTORY = booleanPreferencesKey("watch_history_enabled")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            backgroundPlayback = prefs[Keys.BACKGROUND_PLAYBACK] ?: true,
            autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: true,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            autoLoopTrack = prefs[Keys.AUTO_LOOP] ?: false,
            audioOnlyDataSaver = prefs[Keys.AUDIO_ONLY_SAVER] ?: false,
            equalizerPreset = EqualizerPreset.fromName(prefs[Keys.EQ_PRESET]),
            sponsorSkipSimulation = prefs[Keys.SPONSOR_SKIP] ?: true,
            themeMode = AppThemeMode.fromName(prefs[Keys.THEME_MODE]),
            watchHistoryEnabled = prefs[Keys.WATCH_HISTORY] ?: true
        )
    }

    suspend fun setBackgroundPlayback(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BACKGROUND_PLAYBACK] = enabled }
    }

    suspend fun setAutoplayNext(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun setAutoLoopTrack(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_LOOP] = enabled }
    }

    suspend fun setAudioOnlyDataSaver(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUDIO_ONLY_SAVER] = enabled }
    }

    suspend fun setEqualizerPreset(preset: EqualizerPreset) {
        context.settingsDataStore.edit { it[Keys.EQ_PRESET] = preset.name }
    }

    suspend fun setSponsorSkipSimulation(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SPONSOR_SKIP] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setWatchHistoryEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WATCH_HISTORY] = enabled }
    }
}
