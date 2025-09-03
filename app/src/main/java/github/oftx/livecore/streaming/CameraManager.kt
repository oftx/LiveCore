package github.oftx.livecore.streaming

import android.content.Context
import android.util.Log
import android.util.Size
import android.view.View
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import github.oftx.livecore.util.YuvConverter
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 负责管理所有与CameraX相关的操作：
 * - 初始化相机
 * - 绑定预览和图像分析
 * - 切换摄像头
 * - 控制闪光灯
 */
class CameraManager(
    private val context: Context,
    private val previewView: PreviewView,
    private val lifecycleOwner: LifecycleOwner
) {
    // 单独的线程用于相机操作，防止阻塞UI线程
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null

    // Listener for raw video frames
    var onFrameAvailable: ((ByteArray) -> Unit)? = null

    // 初始化并启动相机预览
    fun startCamera(lensFacing: Int = CameraSelector.LENS_FACING_BACK) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()

            // 创建并配置预览 UseCase
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            // 创建并配置图像分析 UseCase
            val imageAnalysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(1280, 720)) // Set a specific resolution for encoding
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor) { imageProxy ->
                        // MODIFIED: Access the underlying Image object from the ImageProxy
                        val image = imageProxy.image
                        if (image != null) {
                            // Convert ImageProxy to YUV byte array and pass it to the listener
                            val nv12Bytes = YuvConverter.imageProxyToNv12(image)
                            onFrameAvailable?.invoke(nv12Bytes)
                        } else {
                            Log.w("CameraManager", "ImageProxy's image was null.")
                        }
                        imageProxy.close() // Don't forget to close the ImageProxy
                    }
                }

            // 创建摄像头选择器
            val cameraSelector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()

            try {
                // 在绑定前，必须先解绑所有 UseCase
                cameraProvider?.unbindAll()

                // 将 UseCase 绑定到相机的生命周期
                camera = cameraProvider?.bindToLifecycle(
                    lifecycleOwner, cameraSelector, preview, imageAnalysis
                )

                // 绑定成功后，隐藏占位文本
                (previewView.parent as? View)?.findViewById<View>(github.oftx.livecore.R.id.text_preview_placeholder)
                    ?.visibility = View.GONE

            } catch (exc: Exception) {
                Log.e("CameraManager", "Use case binding failed", exc)
            }

        }, ContextCompat.getMainExecutor(context))
    }

    // 切换闪光灯
    fun toggleFlash(enable: Boolean) {
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            camera?.cameraControl?.enableTorch(enable)
        }
    }

    // 停止相机并释放资源
    fun shutdown() {
        cameraExecutor.shutdown()
        cameraProvider?.unbindAll()
    }
}