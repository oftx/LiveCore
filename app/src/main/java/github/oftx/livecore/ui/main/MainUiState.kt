package github.oftx.livecore.ui.main

import github.oftx.livecore.streaming.abstraction.ConnectionState

data class MainUiState(
    val connectionState: ConnectionState = ConnectionState.IDLE,
    val isMicOn: Boolean = true,
    val isFlashOn: Boolean = false,
    val primaryStatusText: String = "正在加载配置...",
    // 【修改】提供一个更中性的初始值
    val secondaryStatusText: String = "正在初始化...",
    val streamTimeInSeconds: Long = 0,
    val selectedCamera: CameraSelection = CameraSelection.BACK
)