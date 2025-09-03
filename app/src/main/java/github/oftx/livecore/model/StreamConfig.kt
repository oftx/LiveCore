package github.oftx.livecore.model

/**
 * 封装视频编码所需的全部配置
 */
data class VideoConfig(
    val width: Int = 1280,
    val height: Int = 720,
    val bitrate: Int = 2000 * 1024, // in bps
    val frameRate: Int = 30,
    // H.264/AVC is the most compatible codec
    val mimeType: String = "video/avc"
)

/**
 * 封装音频编码所需的全部配置
 */
data class AudioConfig(
    val bitrate: Int = 128 * 1024, // in bps
    val sampleRate: Int = 44100,
    val isStereo: Boolean = true,
    // AAC is the standard for audio streaming
    val mimeType: String = "audio/mp4a-latm"
)