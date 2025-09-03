package github.oftx.livecore.streaming.abstraction

import github.oftx.livecore.model.AudioConfig
import github.oftx.livecore.model.EncodedFrame
import github.oftx.livecore.model.VideoConfig
import kotlinx.coroutines.flow.SharedFlow

/**
 * 定义音视频编码器行为的接口.
 *
 * 它的职责是接收原始的音视频数据源，对其进行编码，
 * 并通过 Flow 将编码后的数据帧发射出去。
 */
interface Encoder {

    /**
     * 一个可共享的流 (SharedFlow)，用于发射编码后的视频帧.
     * ViewModel 将会监听此 Flow 以获取视频数据并发送给 Streamer.
     */
    val encodedVideoFlow: SharedFlow<EncodedFrame>

    /**
     * 一个可共享的流 (SharedFlow)，用于发射编码后的音频帧.
     * ViewModel 将会监听此 Flow 以获取音频数据并发送给 Streamer.
     */
    val encodedAudioFlow: SharedFlow<EncodedFrame>

    /**
     * 使用指定的配置来准备编码器。
     * 此方法必须在 start() 之前调用。
     *
     * @param videoConfig 视频编码的配置.
     * @param audioConfig 音频编码的配置.
     */
    fun configure(videoConfig: VideoConfig, audioConfig: AudioConfig)

    /**
     * 启动编码过程.
     * 这通常意味着开始从相机和麦克风请求数据，并启动内部的 MediaCodec 实例.
     */
    fun start()

    /**
     * 停止编码过程.
     * 释放所有资源，包括 MediaCodec 实例和对数据源的监听.
     */
    fun stop()
}