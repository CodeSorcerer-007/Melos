package org.melos.music.core.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "melos_preferences")

interface UserPreferencesRepository {
    val isOledDarkTheme: Flow<Boolean>
    val isDarkMode: Flow<Boolean>
    val isGaplessEnabled: Flow<Boolean>
    val isCrossfadeEnabled: Flow<Boolean>
    val crossfadeDurationSeconds: Flow<Int>
    val isReplayGainEnabled: Flow<Boolean>
    val lastTrackId: Flow<String?>
    val lastPlaybackPositionMs: Flow<Long>
    val isWifiOnlyDownloads: Flow<Boolean>

    suspend fun setOledDarkTheme(enabled: Boolean)
    suspend fun setDarkMode(enabled: Boolean)
    suspend fun setGaplessEnabled(enabled: Boolean)
    suspend fun setCrossfadeEnabled(enabled: Boolean)
    suspend fun setCrossfadeDurationSeconds(seconds: Int)
    suspend fun setReplayGainEnabled(enabled: Boolean)
    suspend fun saveLastPlayedState(trackId: String, positionMs: Long)
    suspend fun setWifiOnlyDownloads(enabled: Boolean)
}

class UserPreferencesRepositoryImpl(private val context: Context) : UserPreferencesRepository {

    private object PreferencesKeys {
        val OLED_DARK_THEME = booleanPreferencesKey("oled_dark_theme")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")
        val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
        val CROSSFADE_DURATION = intPreferencesKey("crossfade_duration_seconds")
        val REPLAY_GAIN_ENABLED = booleanPreferencesKey("replay_gain_enabled")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_PLAYBACK_POS = androidx.datastore.preferences.core.longPreferencesKey("last_playback_pos")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
    }

    override val isOledDarkTheme: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.OLED_DARK_THEME] ?: true
    }

    override val isDarkMode: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.DARK_MODE] ?: true
    }

    override val isGaplessEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.GAPLESS_ENABLED] ?: true
    }

    override val isCrossfadeEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.CROSSFADE_ENABLED] ?: false
    }

    override val crossfadeDurationSeconds: Flow<Int> = context.dataStore.data.map {
        it[PreferencesKeys.CROSSFADE_DURATION] ?: 3
    }

    override val isReplayGainEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.REPLAY_GAIN_ENABLED] ?: true
    }

    override val lastTrackId: Flow<String?> = context.dataStore.data.map {
        it[PreferencesKeys.LAST_TRACK_ID]
    }

    override val lastPlaybackPositionMs: Flow<Long> = context.dataStore.data.map {
        it[PreferencesKeys.LAST_PLAYBACK_POS] ?: 0L
    }

    override val isWifiOnlyDownloads: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.WIFI_ONLY_DOWNLOADS] ?: true
    }

    override suspend fun setOledDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.OLED_DARK_THEME] = enabled }
    }

    override suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.DARK_MODE] = enabled }
    }

    override suspend fun setGaplessEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.GAPLESS_ENABLED] = enabled }
    }

    override suspend fun setCrossfadeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.CROSSFADE_ENABLED] = enabled }
    }

    override suspend fun setCrossfadeDurationSeconds(seconds: Int) {
        context.dataStore.edit { it[PreferencesKeys.CROSSFADE_DURATION] = seconds }
    }

    override suspend fun setReplayGainEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.REPLAY_GAIN_ENABLED] = enabled }
    }

    override suspend fun saveLastPlayedState(trackId: String, positionMs: Long) {
        context.dataStore.edit {
            it[PreferencesKeys.LAST_TRACK_ID] = trackId
            it[PreferencesKeys.LAST_PLAYBACK_POS] = positionMs
        }
    }

    override suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.WIFI_ONLY_DOWNLOADS] = enabled }
    }
}
