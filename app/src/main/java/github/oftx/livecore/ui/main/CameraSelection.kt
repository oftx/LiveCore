package github.oftx.livecore.ui.main

import androidx.camera.core.CameraSelector

// 使用枚举来清晰地表示摄像头选项
enum class CameraSelection(val lensFacing: Int) {
    BACK(CameraSelector.LENS_FACING_BACK),
    FRONT(CameraSelector.LENS_FACING_FRONT),
    // 广角/长焦等更复杂的切换逻辑将在后续版本中实现
}