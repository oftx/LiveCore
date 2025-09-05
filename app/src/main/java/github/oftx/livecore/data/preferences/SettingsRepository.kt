package github.oftx.livecore.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "livecore_settings")

class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext

    private object PreferencesKeys {
        // RTMP
        val RTMP_URL = stringPreferencesKey("rtmp_url")
        val STREAM_KEY = stringPreferencesKey("stream_key")

        // Video
        val VIDEO_RESOLUTION = stringPreferencesKey("video_resolution")
        val VIDEO_BITRATE = stringPreferencesKey("video_bitrate")

        // Audio
        val AUDIO_BITRATE = stringPreferencesKey("audio_bitrate")
    }

    // --- RTMP ---
    val rtmpUrlFlow: Flow<String> = appContext.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.RTMP_URL] ?: "" }

    val streamKeyFlow: Flow<String> = appContext.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.STREAM_KEY] ?: "" }

    suspend fun updateRtmpUrl(url: String) {
        appContext.dataStore.edit { it[PreferencesKeys.RTMP_URL] = url }
    }

    suspend fun updateStreamKey(key: String) {
        appContext.dataStore.edit { it[PreferencesKeys.STREAM_KEY] = key }
    }


    // --- Video/Audio ---
    val videoResolutionFlow: Flow<String> = appContext.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.VIDEO_RESOLUTION] ?: "1280x720" }

    val videoBitrateFlow: Flow<String> = appContext.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.VIDEO_BITRATE] ?: "2500000" }

    val audioBitrateFlow: Flow<String> = appContext.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.AUDIO_BITRATE] ?: "128000" }

    // --- 【新增】Update functions for settings ---
    suspend fun updateVideoResolution(resolution: String) {
        appContext.dataStore.edit { it[PreferencesKeys.VIDEO_RESOLUTION] = resolution }
    }

    suspend fun updateVideoBitrate(bitrate: String) {
        appContext.dataStore.edit { it[PreferencesKeys.VIDEO_BITRATE] = bitrate }
    }

    suspend fun updateAudioBitrate(bitrate: String) {
        appContext.dataStore.edit { it[PreferencesKeys.AUDIO_BITRATE] = bitrate }
    }
}