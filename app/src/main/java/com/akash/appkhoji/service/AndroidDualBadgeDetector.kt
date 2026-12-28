package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import com.akash.appkhoji.domain.launcher.DualBadgeDetector
import com.akash.appkhoji.domain.launcher.DualBadgeScorer
import com.akash.appkhoji.domain.launcher.ScreenRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Android 11+ (API 30+) on-device Dual-App badge detector using AccessibilityService.takeScreenshot.
 * Captures a transient in-memory bitmap strictly to inspect the icon corner patch, then recycles immediately.
 * Never saves screenshots to disk or sends anything off-device.
 */
class AndroidDualBadgeDetector(
    private val service: AccessibilityService,
) : DualBadgeDetector {

    private val executor = Executors.newSingleThreadExecutor()

    fun shutdown() {
        executor.shutdownNow()
    }

    override suspend fun isDualBadged(bounds: ScreenRect, isMiniIcon: Boolean): Boolean? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (bounds.isEmpty) return null

        val bitmap = withTimeoutOrNull(850L) { captureScreenBitmap() } ?: return null
        return try {
            withContext(Dispatchers.Default) {
                val leftRect = DualBadgeScorer.badgeCornerRect(bounds, isMiniIcon, rightCorner = false)
                val rightRect = DualBadgeScorer.badgeCornerRect(bounds, isMiniIcon, rightCorner = true)
                val leftScore = sampleRatio(bitmap, leftRect)
                val rightScore = sampleRatio(bitmap, rightRect)
                DualBadgeScorer.isDualBadgeScore(leftScore, rightScore)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun captureScreenBitmap(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            val started = runCatching {
                service.takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    executor,
                    object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                            val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            result.hardwareBuffer.close()
                            val sw = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            if (cont.isActive) cont.resume(sw) else sw?.recycle()
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
                true
            }.getOrDefault(false)
            if (!started && cont.isActive) cont.resume(null)
        }
    }

    private fun sampleRatio(bitmap: Bitmap, rect: ScreenRect): Float {
        val left = rect.left.coerceIn(0, bitmap.width - 1)
        val top = rect.top.coerceIn(0, bitmap.height - 1)
        val right = rect.right.coerceIn(left + 1, bitmap.width)
        val bottom = rect.bottom.coerceIn(top + 1, bitmap.height)
        val w = (right - left).coerceAtLeast(1)
        val h = (bottom - top).coerceAtLeast(1)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, left, top, w, h)
        return DualBadgeScorer.yellowBadgeRatio(pixels)
    }
}
