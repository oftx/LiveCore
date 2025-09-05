package github.oftx.livecore.streaming

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import github.oftx.livecore.R
import github.oftx.livecore.data.preferences.SettingsRepository
import github.oftx.livecore.streaming.abstraction.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class StreamingService : Service(), ConnectChecker {

    private val tag = "StreamingService"
    private val binder = LocalBinder()
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private var rtmpCamera2: RtmpCamera2? = null
    private lateinit var settingsRepository: SettingsRepository

    private val _streamingState = MutableStateFlow(StreamingState())
    val streamingState = _streamingState.asStateFlow()

    companion object {
        private const val NOTIFICATION_ID = 101
        private const val NOTIFICATION_CHANNEL_ID = "LiveCoreStreamingChannel"
    }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("准备就绪"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 让服务在被系统杀死后能自动重启
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        super.onDestroy()
        stopStream()
        stopPreview()
        rtmpCamera2 = null
        serviceJob.cancel()
    }

    inner class LocalBinder : Binder() {
        fun getService(): StreamingService = this@StreamingService
    }

    // --- 公开给 ViewModel 调用的方法 ---

    fun attachView(view: OpenGlView) {
        if (rtmpCamera2 == null) {
            // 首次设置: 创建 RtmpCamera2 实例
            rtmpCamera2 = RtmpCamera2(view, this)
        } else {
            // 重新附加: Activity 重建后，用新 View 替换旧 View
            rtmpCamera2?.replaceView(view)
        }

        // 无论首次还是重新附加，只要 Surface 准备好了就尝试开启预览
        if (view.holder.surface.isValid) {
            startPreview()
        }
    }

    fun detachView() {
        stopPreview()
        // 不要将 rtmpCamera2 设为 null，以便在后台继续推流
    }

    fun startPreview() {
        if (rtmpCamera2?.isOnPreview == false) {
            val facing = rtmpCamera2?.cameraFacing ?: CameraHelper.Facing.BACK
            rtmpCamera2?.startPreview(facing, 1280, 720)
        }
    }

    fun stopPreview() {
        if (rtmpCamera2?.isOnPreview == true) {
            rtmpCamera2?.stopPreview()
        }
    }

    fun toggleStream() {
        if (rtmpCamera2?.isStreaming == true) {
            stopStream()
        } else {
            serviceScope.launch {
                val params = getStreamingParameters()
                if (params != null) {
                    val (url, resolution, bitrates) = params
                    val (width, height) = resolution
                    val (videoBitrate, audioBitrate) = bitrates
                    val orientation = CameraHelper.getCameraOrientation(this@StreamingService)

                    _streamingState.update { it.copy(resolution = resolution) }

                    if(rtmpCamera2?.prepareVideo(width, height, 30, videoBitrate, orientation) == true &&
                        rtmpCamera2?.prepareAudio(audioBitrate, 44100, true) == true) {
                        rtmpCamera2?.startStream(url)
                    } else {
                        onConnectionFailed("无法初始化音视频")
                    }
                }
            }
        }
    }

    fun toggleMic() {
        val isMuted = rtmpCamera2?.isAudioMuted ?: true
        if (isMuted) rtmpCamera2?.enableAudio() else rtmpCamera2?.disableAudio()
        _streamingState.update { it.copy(isMicOn = !isMuted) }
    }

    fun toggleFlash() {
        try {
            if (rtmpCamera2?.isLanternEnabled == true) rtmpCamera2?.disableLantern()
            else rtmpCamera2?.enableLantern()
            _streamingState.update { it.copy(isFlashOn = rtmpCamera2?.isLanternEnabled == true) }
        } catch (e: Exception) {
            Log.e(tag, "闪光灯切换失败", e)
            _streamingState.update { it.copy(isFlashOn = false) }
        }
    }

    fun switchCamera() {
        rtmpCamera2?.switchCamera()
    }

    private fun stopStream() {
        if (rtmpCamera2?.isStreaming == true) {
            rtmpCamera2?.stopStream()
        }
    }

    private suspend fun getStreamingParameters(): Triple<String, Pair<Int, Int>, Pair<Int, Int>>? {
        val rtmpUrl = settingsRepository.rtmpUrlFlow.first().trim()
        val streamKey = settingsRepository.streamKeyFlow.first().trim()
        val resolutionStr = settingsRepository.videoResolutionFlow.first()
        val videoBitrateStr = settingsRepository.videoBitrateFlow.first()
        val audioBitrateStr = settingsRepository.audioBitrateFlow.first()

        if (rtmpUrl.isBlank() || streamKey.isBlank()) {
            onConnectionFailed("服务器地址或推流密钥为空")
            return null
        }

        val finalUrl = if (streamKey.startsWith("?")) "${rtmpUrl.trimEnd('/')}/stream$streamKey"
        else "${rtmpUrl.trimEnd('/')}/${streamKey.trimStart('/')}"

        if (!finalUrl.startsWith("rtmp", ignoreCase = true)) {
            onConnectionFailed("无效的 RTMP 地址")
            return null
        }

        val resolution = try {
            resolutionStr.split('x').let { it[0].toInt() to it[1].toInt() }
        } catch (e: Exception) {
            Log.e(tag, "无法解析分辨率: $resolutionStr", e); 1280 to 720
        }
        val videoBitrate = videoBitrateStr.toIntOrNull() ?: 2500000
        val audioBitrate = audioBitrateStr.toIntOrNull() ?: 128000

        return Triple(finalUrl, resolution, videoBitrate to audioBitrate)
    }

    // --- 前台服务通知 ---

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID, "直播服务", NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(statusText: String): Notification {
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("LiveCore 直播服务")
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_settings) // 建议替换为更合适的图标
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(statusText: String) {
        val notification = createNotification(statusText)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    // --- ConnectChecker 接口实现 ---

    override fun onConnectionStarted(url: String) {
        _streamingState.update { it.copy(connectionState = ConnectionState.CONNECTING) }
        updateNotification("正在连接...")
    }

    override fun onConnectionSuccess() {
        _streamingState.update { it.copy(connectionState = ConnectionState.CONNECTED) }
        updateNotification("直播中")
    }

    override fun onConnectionFailed(reason: String) {
        _streamingState.update { it.copy(connectionState = ConnectionState.FAILED, connectionFailedReason = reason) }
        updateNotification("连接失败")
    }

    override fun onNewBitrate(bitrate: Long) {
        _streamingState.update { it.copy(bitrate = bitrate) }
    }

    override fun onDisconnect() {
        _streamingState.update { it.copy(connectionState = ConnectionState.DISCONNECTED) }
        updateNotification("已断开")
    }

    override fun onAuthError() {
        _streamingState.update { it.copy(connectionState = ConnectionState.FAILED, connectionFailedReason = "认证失败") }
        updateNotification("认证失败")
    }

    override fun onAuthSuccess() { /* 无操作 */ }
}