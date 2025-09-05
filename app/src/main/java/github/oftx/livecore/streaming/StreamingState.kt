package github.oftx.livecore.streaming

import github.oftx.livecore.streaming.abstraction.ConnectionState

/**
 * 封装直播服务的所有实时状态
 */
data class StreamingState(
    val connectionState: ConnectionState = ConnectionState.IDLE,
    val isMicOn: Boolean = true,
    val isFlashOn: Boolean = false,
    val bitrate: Long = 0,
    val resolution: Pair<Int, Int> = 1280 to 720,
    val connectionFailedReason: String? = null
)