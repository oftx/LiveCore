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

    // MODIFIED: This method has been removed as it's no longer needed.

    fun toggleStreaming() {
        if (rtmpCamera2?.isStreaming == true) {
            stopStreaming()
        } else {
            startStreaming()
        }
    }

    private fun startStreaming() {
        if (streamingJob?.isActive == true) return

        streamingJob = viewModelScope.launch {
            val url = settingsRepository.streamUrlFlow.first()
            if (url.isBlank() || !url.startsWith("rtmp", ignoreCase = true)) {
                _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "错误: 无效的 RTMP 地址。") }
                return@launch
            }

            rtmpCamera2?.let { streamer ->
                val videoSuccess = streamer.prepareVideo(
                    1920, 1080, 30, 2500 * 1024,
                    CameraHelper.getCameraOrientation(getApplication())
                )
                val audioSuccess = streamer.prepareAudio(128 * 1024, 44100, true)

                if (videoSuccess && audioSuccess) {
                    streamer.startStream(url)
                } else {
                    _uiState.update { state -> state.copy(secondaryStatusText = "错误: 准备推流失败。") }
                }
            }
        }
    }

    private fun stopStreaming() {
        rtmpCamera2?.stopStream()
        _uiState.update { it.copy(secondaryStatusText = "推流已停止") }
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
        _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "连接失败: $reason") }
        rtmpCamera2?.stopStream()
    }
    override fun onNewBitrate(bitrate: Long) {
        _uiState.update {
            val bitrateKbps = bitrate / 1024
            it.copy(primaryStatusText = "1920x1080 | 30FPS | $bitrateKbps kbps")
        }
    }
    override fun onDisconnect() {
        _uiState.update { it.copy(connectionState = ConnectionState.DISCONNECTED, secondaryStatusText = "已断开") }
    }
    override fun onAuthError() {
        _uiState.update { it.copy(connectionState = ConnectionState.FAILED, secondaryStatusText = "认证失败") }
    }
    override fun onAuthSuccess() {
        // No specific UI change needed
    }
}