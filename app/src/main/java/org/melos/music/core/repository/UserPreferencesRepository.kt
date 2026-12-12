package org.melos.music.core.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.model.SyncCategory
import java.util.UUID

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

    // Musify-inspired feature preferences
    val audioQualityPreference: Flow<AudioQualityPreference>
    val isSponsorBlockEnabled: Flow<Boolean>
    val isAutoPickEnabled: Flow<Boolean>
    val isOfflineMode: Flow<Boolean>
    val isWrappedEnabled: Flow<Boolean>
    val isLocalSyncEnabled: Flow<Boolean>
    val localSyncCategories: Flow<Set<SyncCategory>>
    val localSyncLastSyncedAt: Flow<Long>

    // Persisted EQ state
    val equalizerEnabled: Flow<Boolean>
    val equalizerPreset: Flow<String>
    val equalizerBandsJson: Flow<String?>
    val bassBoostStrength: Flow<Int>
    val virtualizerStrength: Flow<Int>

    suspend fun setOledDarkTheme(enabled: Boolean)
    suspend fun setDarkMode(enabled: Boolean)
    suspend fun setGaplessEnabled(enabled: Boolean)
    suspend fun setCrossfadeEnabled(enabled: Boolean)
    suspend fun setCrossfadeDurationSeconds(seconds: Int)
    suspend fun setReplayGainEnabled(enabled: Boolean)
    suspend fun saveLastPlayedState(trackId: String, positionMs: Long)
    suspend fun setWifiOnlyDownloads(enabled: Boolean)

    suspend fun setAudioQualityPreference(preference: AudioQualityPreference)
    suspend fun setSponsorBlockEnabled(enabled: Boolean)
    suspend fun setAutoPickEnabled(enabled: Boolean)
    suspend fun setOfflineMode(enabled: Boolean)
    suspend fun setWrappedEnabled(enabled: Boolean)
    suspend fun setLocalSyncEnabled(enabled: Boolean)
    suspend fun setLocalSyncCategories(categories: Set<SyncCategory>)
    suspend fun setLocalSyncLastSyncedAt(timestampMs: Long)
    suspend fun getOrCreateLocalSyncDeviceId(): String

    suspend fun saveEqualizerState(
        enabled: Boolean,
        presetName: String,
        bandsJson: String,
        bassBoost: Int,
        virtualizer: Int
    )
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
        val LAST_PLAYBACK_POS = longPreferencesKey("last_playback_pos")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")

        val AUDIO_QUALITY = stringPreferencesKey("audio_quality_preference")
        val SPONSOR_BLOCK_ENABLED = booleanPreferencesKey("sponsor_block_enabled")
        val AUTO_PICK_ENABLED = booleanPreferencesKey("auto_pick_enabled")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val WRAPPED_ENABLED = booleanPreferencesKey("wrapped_enabled")
        val LOCAL_SYNC_ENABLED = booleanPreferencesKey("local_sync_enabled")
        val LOCAL_SYNC_CATEGORIES = stringPreferencesKey("local_sync_categories")
        val LOCAL_SYNC_LAST_SYNCED_AT = longPreferencesKey("local_sync_last_synced_at")
        val LOCAL_SYNC_DEVICE_ID = stringPreferencesKey("local_sync_device_id")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS_JSON = stringPreferencesKey("eq_bands_json")
        val EQ_BASS_BOOST = intPreferencesKey("eq_bass_boost")
        val EQ_VIRTUALIZER = intPreferencesKey("eq_virtualizer")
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

    override val audioQualityPreference: Flow<AudioQualityPreference> = context.dataStore.data.map { prefs ->
        runCatching {
            AudioQualityPreference.valueOf(prefs[PreferencesKeys.AUDIO_QUALITY] ?: AudioQualityPreference.HIGH.name)
        }.getOrDefault(AudioQualityPreference.HIGH)
    }

    override val isSponsorBlockEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.SPONSOR_BLOCK_ENABLED] ?: true
    }

    override val isAutoPickEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.AUTO_PICK_ENABLED] ?: true
    }

    override val isOfflineMode: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.OFFLINE_MODE] ?: false
    }

    override val isWrappedEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.WRAPPED_ENABLED] ?: true
    }

    override val isLocalSyncEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.LOCAL_SYNC_ENABLED] ?: false
    }

    override val localSyncCategories: Flow<Set<SyncCategory>> = context.dataStore.data.map { prefs ->
        val raw = prefs[PreferencesKeys.LOCAL_SYNC_CATEGORIES]
        if (raw.isNullOrBlank()) {
            SyncCategory.entries.toSet()
        } else {
            raw.split(",")
                .mapNotNull { name -> SyncCategory.entries.firstOrNull { it.wireName == name } }
                .toSet()
                .ifEmpty { SyncCategory.entries.toSet() }
        }
    }

    override val localSyncLastSyncedAt: Flow<Long> = context.dataStore.data.map {
        it[PreferencesKeys.LOCAL_SYNC_LAST_SYNCED_AT] ?: 0L
    }

    override val equalizerEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PreferencesKeys.EQ_ENABLED] ?: false
    }

    override val equalizerPreset: Flow<String> = context.dataStore.data.map {
        it[PreferencesKeys.EQ_PRESET] ?: "Flat"
    }

    override val equalizerBandsJson: Flow<String?> = context.dataStore.data.map {
        it[PreferencesKeys.EQ_BANDS_JSON]
    }

    override val bassBoostStrength: Flow<Int> = context.dataStore.data.map {
        it[PreferencesKeys.EQ_BASS_BOOST] ?: 0
    }

    override val virtualizerStrength: Flow<Int> = context.dataStore.data.map {
        it[PreferencesKeys.EQ_VIRTUALIZER] ?: 0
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

    override suspend fun setAudioQualityPreference(preference: AudioQualityPreference) {
        context.dataStore.edit { it[PreferencesKeys.AUDIO_QUALITY] = preference.name }
    }

    override suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SPONSOR_BLOCK_ENABLED] = enabled }
    }

    override suspend fun setAutoPickEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.AUTO_PICK_ENABLED] = enabled }
    }

    override suspend fun setOfflineMode(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.OFFLINE_MODE] = enabled }
    }

    override suspend fun setWrappedEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.WRAPPED_ENABLED] = enabled }
    }

    override suspend fun setLocalSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.LOCAL_SYNC_ENABLED] = enabled }
    }

    override suspend fun setLocalSyncCategories(categories: Set<SyncCategory>) {
        val serialized = categories.joinToString(",") { it.wireName }
        context.dataStore.edit { it[PreferencesKeys.LOCAL_SYNC_CATEGORIES] = serialized }
    }

    override suspend fun setLocalSyncLastSyncedAt(timestampMs: Long) {
        context.dataStore.edit { it[PreferencesKeys.LOCAL_SYNC_LAST_SYNCED_AT] = timestampMs }
    }

    override suspend fun getOrCreateLocalSyncDeviceId(): String {
        val current = context.dataStore.data.first()[PreferencesKeys.LOCAL_SYNC_DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val generated = UUID.randomUUID().toString().replace("-", "")
        context.dataStore.edit { it[PreferencesKeys.LOCAL_SYNC_DEVICE_ID] = generated }
        return generated
    }

    override suspend fun saveEqualizerState(
        enabled: Boolean,
        presetName: String,
        bandsJson: String,
        bassBoost: Int,
        virtualizer: Int
    ) {
        context.dataStore.edit {
            it[PreferencesKeys.EQ_ENABLED] = enabled
            it[PreferencesKeys.EQ_PRESET] = presetName
            it[PreferencesKeys.EQ_BANDS_JSON] = bandsJson
            it[PreferencesKeys.EQ_BASS_BOOST] = bassBoost
            it[PreferencesKeys.EQ_VIRTUALIZER] = virtualizer
        }
    }
}
