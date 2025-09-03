package github.oftx.livecore.streaming.rtmp

import android.media.MediaCodec
import android.util.Log
import com.github.pedroSG94.rtmp.utils.ConnectCheckerRtmp
import com.github.pedroSG94.rtmp.rtmp.RtmpClient
import github.oftx.livecore.model.StreamStats
import github.oftx.livecore.streaming.abstraction.ConnectionState
import github.oftx.livecore.streaming.abstraction.Streamer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.coroutines.resume

/**
 * 使用 RTMP 协议的 Streamer 实现。
 * 此类封装了 rtmp-rtsp-stream-client-java 库。
 */
class RtmpStreamer : Streamer, ConnectCheckerRtmp {

    private val TAG = "RtmpStreamer"
    private val rtmpClient: RtmpClient = RtmpClient(this)

    private val _connectionState = MutableStateFlow(ConnectionState.IDLE)
    override val connectionState = _connectionState.asStateFlow()

    // 用于桥接 connect() 回调的辅助属性
    @Volatile
    private var oneTimeConnectionCallback: ((Boolean) -> Unit)? = null

    // 在 configureVideo 阶段，我们不需要对 RtmpClient 做任何事。
    // 关键的 SPS/PPS 数据将从编码后的第一帧视频中提取。
    override fun configureVideo(width: Int, height: Int, bitrate: Int, rotation: Int) {
        // Configuration is handled when the first video frame (with config flag) is sent.
    }

    override fun configureAudio(bitrate: Int, sampleRate: Int, isStereo: Boolean) {
        rtmpClient.prepareAudio(bitrate, sampleRate, isStereo, false, false)
    }

    override suspend fun connect(url: String): Boolean = withContext(Dispatchers.IO) {
        // 使用 suspendCancellableCoroutine 将基于回调的异步操作转换为挂起函数
        suspendCancellableCoroutine { continuation ->
            // 如果协程在连接完成前被取消，清理回调
            continuation.invokeOnCancellation {
                oneTimeConnectionCallback = null
            }

            // 设置一个一次性的回调，用于恢复协程
            oneTimeConnectionCallback = { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }

            // 更新状态并开始连接
            _connectionState.value = ConnectionState.CONNECTING
            rtmpClient.setReTries(0) // 禁止库的自动重连，由我们的业务逻辑控制
            rtmpClient.connect(url)
        }
    }

    override fun disconnect() {
        rtmpClient.disconnect()
    }

    override fun sendVideo(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        // 检查这一帧是否是包含解码器配置信息（SPS/PPS）的特殊帧
        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
            Log.d(TAG, "Extracting and setting SPS/PPS from codec config frame.")
            val (sps, pps) = parseSpsPpsFromConfigBuffer(buffer)
            if (sps != null && pps != null) {
                rtmpClient.setSpsPps(sps, pps)
            } else {
                Log.e(TAG, "Failed to parse SPS/PPS from config buffer.")
            }
        } else {
            // 如果是普通的视频数据帧，直接发送
            rtmpClient.sendVideo(buffer, info)
        }
    }

    override fun sendAudio(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        rtmpClient.sendAudio(buffer, info)
    }

    override fun getStreamStats(): StreamStats {
        val totalDroppedFrames = rtmpClient.droppedAudioFrames + rtmpClient.droppedVideoFrames
        return StreamStats(
            videoBitrate = rtmpClient.bitrate / 1024, // library provides bps, we want kbps
            // The library doesn't seem to provide audio-only bitrate.
            audioBitrate = 0,
            droppedFrames = totalDroppedFrames.toInt(),
            // Latency is not directly provided by the library.
            networkLatency = 0
        )
    }

    // --- ConnectCheckerRtmp 接口实现 ---

    override fun onConnectionSuccessRtmp() {
        Log.i(TAG, "RTMP connection success")
        _connectionState.value = ConnectionState.CONNECTED
        oneTimeConnectionCallback?.invoke(true)
        oneTimeConnectionCallback = null // 清理一次性回调
    }

    override fun onConnectionFailedRtmp(reason: String) {
        Log.e(TAG, "RTMP connection failed: $reason")
        rtmpClient.stopStream() // 确保资源被清理
        _connectionState.value = ConnectionState.FAILED
        oneTimeConnectionCallback?.invoke(false)
        oneTimeConnectionCallback = null
    }

    override fun onNewBitrateRtmp(bitrate: Long) {
        // This is for adaptive bitrate feedback. We can log it for now.
        Log.d(TAG, "RTMP new bitrate suggestion: $bitrate bps")
    }

    override fun onDisconnectRtmp() {
        Log.i(TAG, "RTMP disconnected")
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    override fun onAuthErrorRtmp() {
        Log.e(TAG, "RTMP auth error")
        _connectionState.value = ConnectionState.FAILED
        oneTimeConnectionCallback?.invoke(false)
        oneTimeConnectionCallback = null
    }

    override fun onAuthSuccessRtmp() {
        Log.i(TAG, "RTMP auth success")
        // This is part of the connection process, no state change needed here.
    }

    /**
     * 从 MediaCodec 的配置缓冲区中解析出 SPS 和 PPS NALU。
     * H.264 的配置帧通常格式为: [start code][SPS NALU][start code][PPS NALU]
     */
    private fun parseSpsPpsFromConfigBuffer(configBuffer: ByteBuffer): Pair<ByteBuffer?, ByteBuffer?> {
        configBuffer.rewind()
        // 寻找第二个起始码 (0x00000001)
        var secondStartCodeIndex = -1
        for (i in 4 until configBuffer.limit() - 3) {
            if (configBuffer.get(i).toInt() == 0 &&
                configBuffer.get(i + 1).toInt() == 0 &&
                configBuffer.get(i + 2).toInt() == 0 &&
                configBuffer.get(i + 3).toInt() == 1
            ) {
                secondStartCodeIndex = i
                break
            }
        }

        if (secondStartCodeIndex == -1) {
            Log.w(TAG, "Could not find PPS in config buffer.")
            return Pair(null, null)
        }

        // 提取 SPS
        val spsBuffer = configBuffer.duplicate()
        spsBuffer.position(4) // 跳过第一个起始码
        spsBuffer.limit(secondStartCodeIndex)
        val sps = spsBuffer.slice()

        // 提取 PPS
        val ppsBuffer = configBuffer.duplicate()
        ppsBuffer.position(secondStartCodeIndex + 4) // 跳过第二个起始码
        val pps = ppsBuffer.slice()

        return Pair(sps, pps)
    }
}