package github.oftx.livecore.ui.main

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// 定义一个数据类来封装整个主界面的所有状态
data class MainUiState(
    val isStreaming: Boolean = false,
    val isMicOn: Boolean = true,
    val isFlashOn: Boolean = false,
    val primaryStatusText: String = "预设 60FPS | 3200 kbps | 1920x1080",
    val secondaryStatusText: String = "请先设置目标推流服务器",
    val streamTimeInSeconds: Long = 0,
    val selectedCamera: CameraSelection = CameraSelection.BACK // <-- 新增状态
)

class MainViewModel : ViewModel() {
    // 使用 MutableStateFlow 来持有和管理UI状态
    private val _uiState = MutableStateFlow(MainUiState())
    // 暴露一个不可变的 StateFlow 供UI层观察
    val uiState = _uiState.asStateFlow()

    // 当用户点击推流控制按钮时调用
    fun toggleStreaming() {
        // 更新 isStreaming 状态
        _uiState.update { currentState ->
            currentState.copy(isStreaming = !currentState.isStreaming)
        }
        // TODO: 在这里添加调用 Streamer 开始/停止推流的真实逻辑
    }

    // 当用户点击麦克风按钮时调用
    fun toggleMicrophone() {
        _uiState.update { currentState ->
            currentState.copy(isMicOn = !currentState.isMicOn)
        }
        // TODO: 在这里添加真实静音的逻辑
    }

    // 当用户点击闪光灯按钮时调用
    fun toggleFlash() {
        _uiState.update { currentState ->
            currentState.copy(isFlashOn = !currentState.isFlashOn)
        }
    }

    // <-- 新增方法 -->
    // 当用户点击摄像头选择按钮时调用
    fun selectCamera(selection: CameraSelection) {
        _uiState.update { it.copy(selectedCamera = selection) }
    }

    // TODO: 添加一个计时器来更新 streamTimeInSeconds
}