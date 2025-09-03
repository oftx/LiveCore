package github.oftx.livecore.util

import android.media.Image
import java.nio.ByteBuffer

/**
 * A utility class to convert YUV data from an ImageProxy to a ByteArray.
 */
object YuvConverter {

    /**
     * Converts an ImageProxy in YUV_420_888 format to a NV12 byte array.
     * NV12 is a common format supported by many hardware encoders.
     */
    fun imageProxyToNv12(image: Image): ByteArray {
        val width = image.width
        val height = image.height
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv12 = ByteArray(ySize + uSize + vSize)

        // Copy Y plane
        yBuffer.get(nv12, 0, ySize)

        // The U and V planes are swapped for NV21 vs NV12.
        // For NV12, the V plane data comes first, followed by the U plane data.
        // We need to interleave U and V planes into a single VU plane.
        val uvPixelStride = image.planes[1].pixelStride
        if (uvPixelStride == 2) { // Standard VU interleave
            vBuffer.get(nv12, ySize, vSize)
            uBuffer.get(nv12, ySize + vSize, uSize - 1) // Copy U, skipping the last byte if it's padding
            // Fix the last U value
            nv12[ySize + vSize + uSize - 1] = uBuffer.get(uSize - 1)
        } else { // Manual interleave if not standard
            val uvPlane = ByteArray(uSize + vSize)
            vBuffer.get(uvPlane, 0, vSize)
            uBuffer.get(uvPlane, vSize, uSize)

            for (i in 0 until uSize) {
                nv12[ySize + 2 * i] = uvPlane[i]       // V
                nv12[ySize + 2 * i + 1] = uvPlane[uSize + i] // U
            }
        }
        return nv12
    }
}