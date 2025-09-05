package github.oftx.livecore.ui.main

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pedro.library.view.OpenGlView
import github.oftx.livecore.data.preferences.SettingsRepository
import github.oftx.livecore.streaming.StreamingService
import github.oftx.livecore.streaming.abstraction.ConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch // <-- 【修正】修正了错误的 import

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState = _uiState.asStateFlow()

    private val settingsRepository = SettingsRepository(application)
    private var streamingService: StreamingService? = null
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StreamingService.LocalBinder
            streamingService = binder.getService()
            isBound = true
            observeServiceState()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isBound = false
            streamingService = null
        }
    }

    init {
        // 启动并绑定到服务
        val intent = Intent(application, StreamingService::class.java)
        application.startForegroundService(intent)
        application.bindService(intent, connection, Context.BIND_AUTO_CREATE)

        // 同时观察设置项，以便在服务连接前显示预设状态
        observeSettingsForPresetStatus()
    }

    private fun observeServiceState() {
        streamingService?.let { service ->
            viewModelScope.launch { // <-- 【确保】所有 collect 都在 viewModelScope.launch 内部
                combine(
                    service.streamingState,
                    settingsRepository.rtmpUrlFlow,
                    settingsRepository.streamKeyFlow
                ) { serviceState, rtmpUrl, streamKey ->
                    val (primaryText, secondaryText) = getStatusTexts(serviceState, rtmpUrl, streamKey)

                    MainUiState(
                        connectionState = serviceState.connectionState,
                        isMicOn = serviceState.isMicOn,
                        isFlashOn = serviceState.isFlashOn,
                        primaryStatusText = primaryText,
                        secondaryStatusText = secondaryText
                    )
                }.collect { newState ->
                    _uiState.value = newState
                }
            }
        }
    }

    private suspend fun getStatusTexts(
        serviceState: github.oftx.livecore.streaming.StreamingState,
        rtmpUrl: String,
        streamKey: String
    ): Pair<String, String> {
        // 从设置中获取预设状态文本
        val resolutionStr = settingsRepository.videoResolutionFlow.first()
        val videoBps = settingsRepository.videoBitrateFlow.first()
        val audioBps = settingsRepository.audioBitrateFlow.first()
        val videoKbps = (videoBps.toIntOrNull() ?: 0) / 1000
        val audioKbps = (audioBps.toIntOrNull() ?: 0) / 1000
        val presetStatusText = "$resolutionStr | $videoKbps + $audioKbps kbps"

        val primaryText: String
        val secondaryText: String

        when (serviceState.connectionState) {
            ConnectionState.CONNECTED -> {
                val currentBitrateKbps = serviceState.bitrate / 1000
                val (width, height) = serviceState.resolution
                primaryText = "$width x$height | 30FPS | $currentBitrateKbps kbps"
                secondaryText = "直播中"
            }
            ConnectionState.CONNECTING -> {
                primaryText = presetStatusText
                secondaryText = "正在连接..."
            }
            ConnectionState.DISCONNECTED -> {
                primaryText = presetStatusText
                secondaryText = "已断开"
            }
            ConnectionState.FAILED -> {
                primaryText = presetStatusText
                secondaryText = "失败: ${serviceState.connectionFailedReason ?: "未知错误"}"
            }
            ConnectionState.IDLE -> {
                primaryText = presetStatusText
                secondaryText = if (rtmpUrl.isBlank() || streamKey.isBlank()) {
                    "请设置推流地址和密钥"
                } else {
                    "准备就绪"
                }
            }
        }
        return Pair(primaryText, secondaryText)
    }

    private fun observeSettingsForPresetStatus() {
        viewModelScope.launch { // <-- 【确保】所有 collect 都在 viewModelScope.launch 内部
            combine(
                settingsRepository.videoResolutionFlow,
                settingsRepository.videoBitrateFlow,
                settingsRepository.audioBitrateFlow
            ) { resolution, videoBps, audioBps ->
                val videoKbps = (videoBps.toIntOrNull() ?: 0) / 1000
                val audioKbps = (audioBps.toIntOrNull() ?: 0) / 1000
                "$resolution | $videoKbps + $audioKbps kbps"
            }.collect { formattedPreset ->
                if (_uiState.value.connectionState == ConnectionState.IDLE) {
                    _uiState.update { it.copy(primaryStatusText = formattedPreset) }
                }
            }
        }
    }

    // --- UI 调用的公共方法 ---

    fun toggleStreaming() {
        streamingService?.toggleStream()
    }

    fun toggleMic() {
        streamingService?.toggleMic()
    }

    fun toggleFlash() {
        streamingService?.toggleFlash()
    }

    fun switchCamera() {
        streamingService?.switchCamera()
    }

    fun attachView(openGlView: OpenGlView) {
        streamingService?.attachView(openGlView)
    }

    fun detachView() {
        streamingService?.detachView()
    }

    override fun onCleared() {
        super.onCleared()
        if (isBound) {
            getApplication<Application>().unbindService(connection)
            isBound = false
        }
    }
}