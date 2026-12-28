package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.akash.appkhoji.R
import kotlin.math.abs

/**
 * Draggable TYPE_ACCESSIBILITY_OVERLAY button for Phase 1 Diagnostics.
 * Single tap immediately captures the current screen's accessibility node tree
 * without opening a dialog that could collapse folders or drawers.
 */
class DiagnosticsOverlayController(
    private val service: AccessibilityService,
    private val onCaptureRequested: () -> Unit,
) {
    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: View? = null
    private var labelView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var resetLabelRunnable: Runnable? = null

    val isShowing: Boolean
        get() = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(tag: String) {
        if (rootView != null) {
            updateLabel(tag)
            return
        }

        val density = service.resources.displayMetrics.density
        val padH = (14 * density).toInt()
        val padV = (10 * density).toInt()

        val background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28 * density
            setColor(Color.parseColor("#E61D4ED8"))
            setStroke((1.5f * density).toInt(), Color.parseColor("#CCFFFFFF"))
        }

        val text = TextView(service).apply {
            this.text = formatIdleLabel(tag)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            paint.isFakeBoldText = true
            isSingleLine = true
        }

        val container = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            this.background = background
            elevation = 8 * density
            addView(text)
        }

        val screenHeight = service.resources.displayMetrics.heightPixels
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (screenHeight * 0.30f).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false
        val touchSlop = (10 * density).toInt()

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val dm = service.resources.displayMetrics
                        params.x = (initialX + dx).coerceIn(0, (dm.widthPixels - container.width).coerceAtLeast(0))
                        params.y = (initialY + dy).coerceIn(
                            (32 * density).toInt(),
                            (dm.heightPixels - container.height - (32 * density).toInt()).coerceAtLeast(0),
                        )
                        val _ = runCatching { windowManager.updateViewLayout(container, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        onCaptureRequested()
                    }
                    true
                }

                else -> false
            }
        }

        val added = runCatching {
            windowManager.addView(container, params)
            true
        }.getOrDefault(false)

        if (added) {
            rootView = container
            labelView = text
            layoutParams = params
        }
    }

    fun updateLabel(tag: String) {
        if (resetLabelRunnable != null) return
        labelView?.text = formatIdleLabel(tag)
    }

    fun showSavedFeedback(nodeCount: Int, currentTag: String) {
        val view = labelView ?: return
        resetLabelRunnable?.let { mainHandler.removeCallbacks(it) }
        view.text = service.getString(R.string.diag_overlay_saved, nodeCount)
        val runnable = Runnable {
            resetLabelRunnable = null
            labelView?.text = formatIdleLabel(currentTag)
        }
        resetLabelRunnable = runnable
        mainHandler.postDelayed(runnable, 1800L)
    }

    fun showErrorFeedback(currentTag: String) {
        val view = labelView ?: return
        resetLabelRunnable?.let { mainHandler.removeCallbacks(it) }
        view.text = service.getString(R.string.diag_overlay_failed)
        val runnable = Runnable {
            resetLabelRunnable = null
            labelView?.text = formatIdleLabel(currentTag)
        }
        resetLabelRunnable = runnable
        mainHandler.postDelayed(runnable, 1800L)
    }

    fun hide() {
        resetLabelRunnable?.let { mainHandler.removeCallbacks(it) }
        resetLabelRunnable = null
        val view = rootView ?: return
        val _ = runCatching { windowManager.removeView(view) }
        rootView = null
        labelView = null
        layoutParams = null
    }

    private fun formatIdleLabel(tag: String): String {
        val shortTag = tag.replace('_', ' ').uppercase()
        return service.getString(R.string.diag_overlay_button, shortTag)
    }
}
