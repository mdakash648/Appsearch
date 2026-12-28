package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.akash.appkhoji.R
import com.akash.appkhoji.ui.popup.SearchPopupActivity
import kotlin.math.abs

/**
 * Draggable floating search bubble (TYPE_ACCESSIBILITY_OVERLAY).
 * Snaps to left/right edge, persists position via callback, hides during scanning/finding.
 */
class FloatingBubbleController(
    private val service: AccessibilityService,
    private val onPositionChanged: (onRightEdge: Boolean, yFraction: Float) -> Unit,
) {
    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null

    val isShowing: Boolean get() = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(onRightEdge: Boolean = true, yFraction: Float = 0.42f) {
        if (rootView != null) return

        val density = service.resources.displayMetrics.density
        val dm = service.resources.displayMetrics
        val sizePx = (52 * density).toInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E62563EB"))
            setStroke((2f * density).toInt(), Color.parseColor("#EEFFFFFF"))
        }

        val glyph = TextView(service).apply {
            text = "⌕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            gravity = Gravity.CENTER
            contentDescription = service.getString(R.string.app_name)
        }

        val container = FrameLayout(service).apply {
            background = bg
            elevation = 8 * density
            addView(glyph, FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER))
        }

        val margin = (6 * density).toInt()
        val maxX = (dm.widthPixels - sizePx - margin).coerceAtLeast(margin)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (onRightEdge) maxX else margin
            y = (dm.heightPixels * yFraction.coerceIn(0.12f, 0.85f)).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false
        val slop = (10 * density).toInt()

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > slop || abs(dy) > slop) dragging = true
                    if (dragging) {
                        val metrics = service.resources.displayMetrics
                        params.x = (initialX + dx).coerceIn(margin, (metrics.widthPixels - sizePx - margin).coerceAtLeast(margin))
                        params.y = (initialY + dy).coerceIn(
                            (48 * density).toInt(),
                            (metrics.heightPixels - sizePx - (48 * density).toInt()).coerceAtLeast(0),
                        )
                        val _ = runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val metrics = service.resources.displayMetrics
                        val snapRight = params.x + sizePx / 2 > metrics.widthPixels / 2
                        params.x = if (snapRight) (metrics.widthPixels - sizePx - margin).coerceAtLeast(margin) else margin
                        val _ = runCatching { wm.updateViewLayout(container, params) }
                        val frac = (params.y.toFloat() / metrics.heightPixels.coerceAtLeast(1)).coerceIn(0.12f, 0.85f)
                        onPositionChanged(snapRight, frac)
                    } else {
                        val intent = Intent(service, SearchPopupActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        val _ = runCatching { service.startActivity(intent) }
                    }
                    true
                }

                else -> false
            }
        }

        val added = runCatching {
            wm.addView(container, params)
            true
        }.getOrDefault(false)
        if (added) rootView = container
    }

    fun hide() {
        val v = rootView ?: return
        val _ = runCatching { wm.removeView(v) }
        rootView = null
    }
}
