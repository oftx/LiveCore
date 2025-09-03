package github.oftx.livecore.streaming.abstraction

import github.oftx.livecore.model.StreamStats
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer

/**
 * 定义推流器行为的接口
 */
interface Streamer {
    /**
     * 提供当前的连接状态，UI层可以观察这个Flow来更新界面
     */
    val connectionState: StateFlow<ConnectionState>

    /**
     * 获取实时的推流统计信息
     */
    fun getStreamStats(): StreamStats

    /**
     * 配置视频参数
     */
    fun configureVideo(width: Int, height: Int, bitrate: Int, rotation: Int)

    /**
     * 配置音频参数
     */
    fun configureAudio(bitrate: Int, sampleRate: Int, isStereo: Boolean)

    /**
     * (挂起函数) 连接到服务器
     * @param url 推流地址
     * @return true 表示连接成功, false 表示失败
     */
    suspend fun connect(url: String): Boolean

    /**
     * 断开连接
     */
    fun disconnect()

    /**
     * 发送已编码的视频数据
     */
    fun sendVideo(buffer: ByteBuffer, info: android.media.MediaCodec.BufferInfo)

    /**
     * 发送已编码的音频数据
     */
    fun sendAudio(buffer: ByteBuffer, info: android.media.MediaCodec.BufferInfo)
}

/**
 * 定义所有可能的连接状态
 */
enum class ConnectionState {
    IDLE,       // 空闲
    CONNECTING, // 连接中
    CONNECTED,  // 已连接 (正在推流)
    FAILED,     // 连接失败
    DISCONNECTED// 已断开
}