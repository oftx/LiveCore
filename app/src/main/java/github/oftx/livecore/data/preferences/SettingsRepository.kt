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

    // 定义所有设置项的 Key
    private object PreferencesKeys {
        val STREAM_URL = stringPreferencesKey("stream_url")
    }

    // 提供一个Flow来实时监听完整的推流地址
    val streamUrlFlow: Flow<String> = appContext.dataStore.data
        .map { preferences: Preferences ->
            preferences[PreferencesKeys.STREAM_URL] ?: ""
        }

    // 提供一个挂起函数来更新完整的推流地址
    suspend fun updateStreamUrl(url: String) {
        appContext.dataStore.edit { settings: MutablePreferences ->
            settings[PreferencesKeys.STREAM_URL] = url
        }
    }
}