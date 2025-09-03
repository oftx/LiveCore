package github.oftx.livecore.model

import android.media.MediaCodec
import java.nio.ByteBuffer

/**
 * 代表一个编码完成的数据帧 (音频或视频)
 *
 * @param data 包含编码后数据的 ByteBuffer.
 * @param info 包含时间戳、flags等元数据的 BufferInfo.
 */
data class EncodedFrame(
    val data: ByteBuffer,
    val info: MediaCodec.BufferInfo
)