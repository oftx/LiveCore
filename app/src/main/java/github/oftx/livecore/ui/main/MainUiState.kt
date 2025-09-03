package github.oftx.livecore.ui.main

import github.oftx.livecore.streaming.abstraction.ConnectionState

// 定义一个数据类来封装整个主界面的所有状态
data class MainUiState(
    // MODIFIED: Replaced isStreaming with a more descriptive state enum
    val connectionState: ConnectionState = ConnectionState.IDLE,
    val isMicOn: Boolean = true,
    val isFlashOn: Boolean = false,
    val primaryStatusText: String = "1280x720 | 30FPS | 2000 kbps", // Example default
    val secondaryStatusText: String = "Ready to stream",
    val streamTimeInSeconds: Long = 0,
    val selectedCamera: CameraSelection = CameraSelection.BACK
)