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

// 通过委托创建DataStore实例，保证在App中是单例
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "livecore_settings")

class SettingsRepository(context: Context) {

    // 获取 applicationContext 以防止内存泄漏
    private val appContext = context.applicationContext

    // 【修改】定义两个独立的 Key
    private object PreferencesKeys {
        val RTMP_URL = stringPreferencesKey("rtmp_url")
        val STREAM_KEY = stringPreferencesKey("stream_key")
    }

    // 【修改】提供一个 Flow 来监听服务器地址
    val rtmpUrlFlow: Flow<String> = appContext.dataStore.data
        .map { preferences: Preferences ->
            preferences[PreferencesKeys.RTMP_URL] ?: ""
        }

    // 【修改】提供一个 Flow 来监听推流密钥
    val streamKeyFlow: Flow<String> = appContext.dataStore.data
        .map { preferences: Preferences ->
            preferences[PreferencesKeys.STREAM_KEY] ?: ""
        }

    // 【修改】提供一个挂起函数来更新服务器地址
    suspend fun updateRtmpUrl(url: String) {
        appContext.dataStore.edit { settings: MutablePreferences ->
            settings[PreferencesKeys.RTMP_URL] = url
        }
    }

    // 【修改】提供一个挂起函数来更新推流密钥
    suspend fun updateStreamKey(key: String) {
        appContext.dataStore.edit { settings: MutablePreferences ->
            settings[PreferencesKeys.STREAM_KEY] = key
        }
    }
}