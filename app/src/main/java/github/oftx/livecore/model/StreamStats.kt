package github.oftx.livecore.model

/**
 * 封装直播状态的统计数据
 * @property videoBitrate 视频实时码率 (kbps)
 * @property audioBitrate 音频实时码率 (kbps)
 * @property networkLatency 网络延迟或缓冲区大小的度量 (ms)
 * @property droppedFrames 丢帧数量
 */
data class StreamStats(
    val videoBitrate: Long = 0,
    val audioBitrate: Long = 0,
    val networkLatency: Int = 0,
    val droppedFrames: Int = 0,
)