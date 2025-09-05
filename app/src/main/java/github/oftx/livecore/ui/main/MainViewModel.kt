package github.oftx.livecore.ui.main

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pedro.common.ConnectChecker
import github.oftx.livecore.data.preferences.SettingsRepository
import github.oftx.livecore.streaming.abstraction.ConnectionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// 【修复】ViewModel 不再持有 RtmpCamera2 实例，只作为 ConnectChecker 和状态管理器
class MainViewModel(application: Application) : AndroidViewModel(application), ConnectChecker {
    private val tag = "MainViewModel"

    private val settingsRepository = SettingsRepository(application)
    private var streamingJob: Job? = null

    // 这两个 StateFlow 用于在回调中恢复状态
    private val rtmpUrlState = MutableStateFlow("")
    private val presetStatusText = MutableStateFlow("正在加载配置...")

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState = _uiState.asStateFlow()

    init {
        observePrimaryStatus()
        observeSecondaryStatus()
    }

    private fun observePrimaryStatus() {
        viewModelScope.launch {
            combine(
                settingsRepository.videoResolutionFlow,
                settingsRepository.videoBitrateFlow,
                settingsRepository.audioBitrateFlow
            ) { resolution, videoBps, audioBps ->
                val videoKbps = (videoBps.toIntOrNull() ?: 0) / 1000
                val audioKbps = (audioBps.toIntOrNull() ?: 0) / 1000
                "$resolution | $videoKbps + $audioKbps kbps"
            }.collect { formattedPreset ->
                presetStatusText.value = formattedPreset
                if (_uiState.value.connectionState != ConnectionState.CONNECTED) {
                    _uiState.update { it.copy(primaryStatusText = formattedPreset) }
                }
            }
        }
    }

    private fun observeSecondaryStatus() {
        viewModelScope.launch {
            settingsRepository.rtmpUrlFlow.collect { rtmpUrl ->
                rtmpUrlState.value = rtmpUrl
                if (_uiState.value.connectionState == ConnectionState.IDLE) {
                    val newText = if (rtmpUrl.isBlank()) "请先设置推流地址" else "准备就绪"
                    _uiState.update { it.copy(secondaryStatusText = newText) }
                }
            }
        }
    }

    /**
     * 【新增】一个公开的 suspend 函数，供 Activity 调用以获取所有推流所需的参数。
     * @return 返回一个包含最终URL和配置的 Triple，如果配置无效则返回 null。
     */
    suspend fun getStreamingParameters(): Triple<String, Pair<Int, Int>, Pair<Int, Int>>? {
        if (!isNetworkAvailable()) {
            _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "错误: 网络未连接。") }
            return null
        }

        val rtmpUrl = rtmpUrlState.value.trim()
        val streamKey = settingsRepository.streamKeyFlow.first().trim()
        val resolutionStr = settingsRepository.videoResolutionFlow.first()
        val videoBitrateStr = settingsRepository.videoBitrateFlow.first()
        val audioBitrateStr = settingsRepository.audioBitrateFlow.first()

        if (rtmpUrl.isBlank()) {
            _uiState.update { it.copy(connectionState = ConnectionState.IDLE, secondaryStatusText = "错误: 请先设置服务器地址。") }
            return null
        }

        if (streamKey.isBlank() && !streamKey.startsWith("?")) {
            _uiState.update { it.copy(connectionState = ConnectionState.IDLE, secondaryStatusText = "错误: 推流密钥不能为空。") }
            return null
        }

        val finalUrl = if (streamKey.startsWith("?")) "${rtmpUrl.trimEnd('/')}/stream$streamKey"
        else "${rtmpUrl.trimEnd('/')}/${streamKey.trimStart('/')}"

        if (!finalUrl.startsWith("rtmp", ignoreCase = true)) {
            _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "错误: 无效的 RTMP 地址。") }
            return null
        }

        val resolution = try {
            resolutionStr.split('x').let { it[0].toInt() to it[1].toInt() }
        } catch (e: Exception) {
            Log.e(tag, "无法解析分辨率: $resolutionStr", e); 1280 to 720
        }
        val videoBitrate = videoBitrateStr.toIntOrNull() ?: 2500000
        val audioBitrate = audioBitrateStr.toIntOrNull() ?: 128000

        // 更新 primaryStatusText 为实时推流状态
        _uiState.update { it.copy(primaryStatusText = "$resolutionStr | 30FPS | ... kbps") }

        return Triple(finalUrl, resolution, videoBitrate to audioBitrate)
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val nw = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(nw) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    // --- 状态更新函数，由 Activity 调用 ---
    fun onStreamingToggled(isStreaming: Boolean) {
        if (!isStreaming) {
            // 准备开始推流
            streamingJob = viewModelScope.launch {
                _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING, secondaryStatusText = "正在准备...") }
            }
        } else {
            // 正在停止推流
            _uiState.update { it.copy(secondaryStatusText = "正在停止...") }
        }
    }

    fun onMicToggled(isMicOn: Boolean) {
        _uiState.update { it.copy(isMicOn = isMicOn) }
    }

    fun onFlashToggled(isFlashOn: Boolean) {
        _uiState.update { it.copy(isFlashOn = isFlashOn) }
    }


    // --- ConnectChecker Implementation ---
    override fun onConnectionStarted(url: String) {
        _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING, secondaryStatusText = "正在连接...") }
    }
    override fun onConnectionSuccess() {
        _uiState.update { it.copy(connectionState = ConnectionState.CONNECTED, secondaryStatusText = "直播中") }
    }
    override fun onConnectionFailed(reason: String) {
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.FAILED,
                secondaryStatusText = "连接失败: $reason",
                primaryStatusText = presetStatusText.value
            )
        }
    }
    override fun onNewBitrate(bitrate: Long) {
        if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
            val resolution = presetStatusText.value.split(" | ")[0]
            _uiState.update {
                val bitrateKbps = bitrate / 1000
                it.copy(primaryStatusText = "$resolution | 30FPS | $bitrateKbps kbps")
            }
        }
    }
    override fun onDisconnect() {
        if (_uiState.value.connectionState != ConnectionState.FAILED) {
            val newText = if (rtmpUrlState.value.isBlank()) "请先设置推流地址" else "已断开, 准备就绪"
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.DISCONNECTED,
                    secondaryStatusText = newText,
                    primaryStatusText = presetStatusText.value
                )
            }
        }
    }
    override fun onAuthError() {
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.FAILED,
                secondaryStatusText = "认证失败",
                primaryStatusText = presetStatusText.value
            )
        }
    }
    override fun onAuthSuccess() { }
}