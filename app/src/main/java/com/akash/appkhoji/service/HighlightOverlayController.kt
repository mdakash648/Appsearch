package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.akash.appkhoji.R
import com.akash.appkhoji.domain.launcher.ScreenRect
import kotlin.math.max
import kotlin.math.min

/**
 * Draws a pulsing highlight circle around the found app icon plus a compact info/close chip.
 * Uses two TYPE_ACCESSIBILITY_OVERLAY windows so the circle itself is 100% pass-through
 * and never blocks taps on the app icon.
 */
class HighlightOverlayController(
    private val service: AccessibilityService,
) {
    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var ringView: PulsingRingView? = null
    private var chipView: View? = null
    private var autoDismissRunnable: Runnable? = null

    val isShowing: Boolean
        get() = ringView != null || chipView != null

    fun show(
        targetBounds: ScreenRect,
        labelText: String,
        durationSeconds: Int = 8,
        isApproximate: Boolean = false,
        onDismissed: () -> Unit = {},
    ) {
        hide()

        val density = service.resources.displayMetrics.density
        val dm = service.resources.displayMetrics
        val padding = (24 * density).toInt()
        val ringSize = max(targetBounds.width, targetBounds.height) + padding * 2
        val ringLeft = targetBounds.centerX - ringSize / 2
        val ringTop = targetBounds.centerY - ringSize / 2

        val ringColor = if (isApproximate) Color.parseColor("#F59E0B") else Color.parseColor("#2563EB")
        val ring = PulsingRingView(service, ringColor, density)
        val ringParams = WindowManager.LayoutParams(
            ringSize,
            ringSize,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ringLeft
            y = ringTop
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val chipBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24 * density
            setColor(Color.parseColor("#EE0F172A"))
            setStroke((1.5f * density).toInt(), ringColor)
        }

        val textView = TextView(service).apply {
            text = labelText
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            paint.isFakeBoldText = true
            isSingleLine = true
        }

        val closeView = TextView(service).apply {
            text = "  ✕"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            paint.isFakeBoldText = true
            setPadding((6 * density).toInt(), 0, (2 * density).toInt(), 0)
            contentDescription = service.getString(R.string.action_close)
        }

        val chip = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = chipBg
            setPadding(
                (14 * density).toInt(),
                (8 * density).toInt(),
                (12 * density).toInt(),
                (8 * density).toInt(),
            )
            elevation = 8 * density
            addView(textView)
            addView(closeView)
            setOnClickListener {
                hide()
                onDismissed()
            }
        }

        chip.measure(
            View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST),
        )
        val chipW = chip.measuredWidth
        val chipH = chip.measuredHeight
        val margin = (12 * density).toInt()
        val placeAbove = targetBounds.top > chipH + (72 * density).toInt()
        val chipY = if (placeAbove) {
            targetBounds.top - chipH - (18 * density).toInt()
        } else {
            min(dm.heightPixels - chipH - margin, targetBounds.bottom + (18 * density).toInt())
        }
        val chipX = (targetBounds.centerX - chipW / 2)
            .coerceIn(margin, (dm.widthPixels - chipW - margin).coerceAtLeast(margin))

        val chipParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = chipX
            y = chipY
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val addedRing = runCatching {
            wm.addView(ring, ringParams)
            true
        }.getOrDefault(false)
        if (addedRing) {
            ringView = ring
            ring.startPulse()
        }

        val addedChip = runCatching {
            wm.addView(chip, chipParams)
            true
        }.getOrDefault(false)
        if (addedChip) {
            chipView = chip
        }

        val dismissMs = durationSeconds.coerceIn(3, 30) * 1000L
        val runnable = Runnable {
            hide()
            onDismissed()
        }
        autoDismissRunnable = runnable
        handler.postDelayed(runnable, dismissMs)
    }

    fun hide() {
        autoDismissRunnable?.let { handler.removeCallbacks(it) }
        autoDismissRunnable = null
        ringView?.let { v ->
            v.stopPulse()
            val _ = runCatching { wm.removeView(v) }
        }
        ringView = null
        chipView?.let { v ->
            val _ = runCatching { wm.removeView(v) }
        }
        chipView = null
    }

    private class PulsingRingView(
        context: Context,
        color: Int,
        private val density: Float,
    ) : View(context) {

        private val mainStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.color = color
            strokeWidth = 5f * density
        }

        private val glowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.color = Color.WHITE
            strokeWidth = 8.5f * density
        }

        private val pulseFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }

        private var pulse = 0f
        private var animator: ValueAnimator? = null

        fun startPulse() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    pulse = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopPulse() {
            animator?.cancel()
            animator = null
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val maxR = min(cx, cy) - 6f * density
            val baseR = maxR * 0.72f
            val outerR = baseR + (maxR - baseR) * pulse

            // Soft pulsing halo
            pulseFill.alpha = (38 * (1f - pulse * 0.6f)).toInt()
            canvas.drawCircle(cx, cy, outerR, pulseFill)

            // Crisp white outline under colored ring for contrast on any wallpaper
            glowStroke.alpha = 210
            canvas.drawCircle(cx, cy, outerR * 0.92f, glowStroke)

            mainStroke.alpha = 255
            canvas.drawCircle(cx, cy, outerR * 0.92f, mainStroke)
        }
    }
}
