package github.oftx.livecore.ui.main

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import github.oftx.livecore.data.preferences.SettingsRepository
import github.oftx.livecore.streaming.abstraction.ConnectionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application), ConnectChecker {
    private val TAG = "MainViewModel"

    private val settingsRepository = SettingsRepository(application)
    private var streamingJob: Job? = null

    private var rtmpCamera2: RtmpCamera2? = null

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState = _uiState.asStateFlow()

    fun setupStreamer(openGlView: OpenGlView) {
        if (rtmpCamera2 == null) {
            rtmpCamera2 = RtmpCamera2(openGlView, this)
        }
    }

    fun startPreview() {
        rtmpCamera2?.startPreview(CameraHelper.Facing.BACK)
    }

    fun stopPreview() {
        if (rtmpCamera2?.isOnPreview == true) {
            rtmpCamera2?.stopPreview()
        }
    }

    fun toggleStreaming() {
        if (_uiState.value.connectionState == ConnectionState.CONNECTING) return // Prevent rapid clicks

        if (rtmpCamera2?.isStreaming == true) {
            stopStreaming()
        } else {
            startStreaming()
        }
    }

    private fun startStreaming() {
        if (streamingJob?.isActive == true) return

        streamingJob = viewModelScope.launch {
            _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING, secondaryStatusText = "正在准备...") }

            val rtmpUrl = settingsRepository.rtmpUrlFlow.first().trim()
            val streamKey = settingsRepository.streamKeyFlow.first().trim()

            if (rtmpUrl.isBlank()) {
                _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "错误: 请先设置服务器地址。") }
                return@launch
            }

            // 【最终修复】为绕过库的解析缺陷，并满足服务器要求，智能构造URL
            val finalUrl: String

            if (streamKey.startsWith("?")) {
                // --- 认证模式 ---
                // 库需要一个两段式路径 (app/stream) 才能正常工作。
                // 为了避免在服务器上创建重复的目录 (app/app)，我们使用一个通用的流名称 "stream"。
                finalUrl = "${rtmpUrl.trimEnd('/')}/stream$streamKey"
            } else {
                // --- 标准模式 ---
                if (streamKey.isBlank()) {
                    _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "错误: 推流密钥不能为空。") }
                    return@launch
                }
                finalUrl = "${rtmpUrl.trimEnd('/')}/${streamKey.trimStart('/')}"
            }

            if (!finalUrl.startsWith("rtmp", ignoreCase = true)) {
                _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "错误: 无效的 RTMP 地址。") }
                return@launch
            }

            try {
                rtmpCamera2?.let { streamer ->
                    // 清除任何可能残留的旧认证信息
                    streamer.streamClient.setAuthorization(null, null)

                    val videoSuccess = streamer.prepareVideo(
                        1920, 1080, 30, 2500 * 1024,
                        CameraHelper.getCameraOrientation(getApplication())
                    )
                    val audioSuccess = streamer.prepareAudio(128 * 1024, 44100, true)

                    if (videoSuccess && audioSuccess) {
                        streamer.startStream(finalUrl)
                    } else {
                        streamer.stopStream()
                        _uiState.update { state ->
                            state.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "错误: 准备推流失败。")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "启动推流时发生异常", e)
                rtmpCamera2?.stopStream()
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.FAILED,
                        secondaryStatusText = "错误: 启动失败 (${e.javaClass.simpleName})"
                    )
                }
            }
        }
    }

    private fun stopStreaming() {
        rtmpCamera2?.stopStream()
        _uiState.update { it.copy(secondaryStatusText = "正在停止...") }
    }

    fun switchCamera() {
        try {
            rtmpCamera2?.switchCamera()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to switch camera", e)
        }
    }

    fun toggleMicrophone() {
        _uiState.update { currentState ->
            val newMicState = !currentState.isMicOn
            if (newMicState) {
                rtmpCamera2?.enableAudio()
            } else {
                rtmpCamera2?.disableAudio()
            }
            currentState.copy(isMicOn = newMicState)
        }
    }

    fun toggleFlash() {
        _uiState.update { currentState ->
            val newFlashState = !currentState.isFlashOn
            try {
                if (newFlashState) {
                    rtmpCamera2?.enableLantern()
                } else {
                    rtmpCamera2?.disableLantern()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to toggle flash", e)
                return@update currentState.copy(isFlashOn = false)
            }
            currentState.copy(isFlashOn = newFlashState)
        }
    }

    fun selectCamera(selection: CameraSelection) {
        // Not implemented, but kept for future use
    }

    override fun onCleared() {
        super.onCleared()
        rtmpCamera2?.stopStream()
    }

    // --- ConnectChecker Implementation ---
    override fun onConnectionStarted(url: String) {
        _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING, secondaryStatusText = "正在连接...") }
    }
    override fun onConnectionSuccess() {
        _uiState.update { it.copy(connectionState = ConnectionState.CONNECTED, secondaryStatusText = "直播中") }
    }
    override fun onConnectionFailed(reason: String) {
        rtmpCamera2?.stopStream()
        _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "连接失败: $reason") }
    }
    override fun onNewBitrate(bitrate: Long) {
        if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
            _uiState.update {
                val bitrateKbps = bitrate / 1024
                it.copy(primaryStatusText = "1920x1080 | 30FPS | $bitrateKbps kbps")
            }
        }
    }
    override fun onDisconnect() {
        if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
            _uiState.update { it.copy(connectionState = ConnectionState.DISCONNECTED, secondaryStatusText = "已断开") }
        }
    }
    override fun onAuthError() {
        rtmpCamera2?.stopStream()
        _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "认证失败") }
    }
    override fun onAuthSuccess() {
        // No specific UI change needed
    }
}