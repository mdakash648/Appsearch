package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.akash.appkhoji.R

/**
 * Compact TYPE_ACCESSIBILITY_OVERLAY pill showing live search progress with a Cancel button,
 * or a Not Found message with "Open app" and "Rescan" actions.
 */
class StatusOverlayController(
    private val service: AccessibilityService,
) {
    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var rootView: View? = null
    private var messageView: TextView? = null
    private var actionContainer: LinearLayout? = null
    private var dismissRunnable: Runnable? = null

    fun showProgress(message: String, onCancel: () -> Unit) {
        cancelAutoDismiss()
        val density = service.resources.displayMetrics.density
        if (rootView == null) {
            createShell(density)
        }
        messageView?.text = message
        val actions = actionContainer ?: return
        actions.removeAllViews()
        actions.addView(
            makeButton(
                label = service.getString(R.string.action_cancel),
                textColor = Color.parseColor("#FCA5A5"),
                density = density,
                onClick = {
                    hide()
                    onCancel()
                },
            ),
        )
    }

    fun showNotFound(
        appLabel: String,
        onOpenApp: () -> Unit,
        onRescan: () -> Unit,
    ) {
        cancelAutoDismiss()
        val density = service.resources.displayMetrics.density
        if (rootView == null) {
            createShell(density)
        }
        messageView?.text = service.getString(R.string.find_not_found, appLabel)
        val actions = actionContainer ?: return
        actions.removeAllViews()
        actions.addView(
            makeButton(
                label = service.getString(R.string.home_action_open),
                textColor = Color.parseColor("#93C5FD"),
                density = density,
                onClick = {
                    hide()
                    onOpenApp()
                },
            ),
        )
        actions.addView(
            makeButton(
                label = service.getString(R.string.find_action_rescan),
                textColor = Color.parseColor("#5EEAD4"),
                density = density,
                onClick = {
                    hide()
                    onRescan()
                },
            ),
        )
        actions.addView(
            makeButton(
                label = "✕",
                textColor = Color.parseColor("#CBD5E1"),
                density = density,
                onClick = { hide() },
            ),
        )

        val runnable = Runnable { hide() }
        dismissRunnable = runnable
        handler.postDelayed(runnable, 10_000L)
    }

    fun showBriefMessage(message: String, durationMs: Long = 3_000L) {
        cancelAutoDismiss()
        val density = service.resources.displayMetrics.density
        if (rootView == null) {
            createShell(density)
        }
        messageView?.text = message
        actionContainer?.removeAllViews()
        val runnable = Runnable { hide() }
        dismissRunnable = runnable
        handler.postDelayed(runnable, durationMs)
    }

    fun hide() {
        cancelAutoDismiss()
        val view = rootView ?: return
        val _ = runCatching { wm.removeView(view) }
        rootView = null
        messageView = null
        actionContainer = null
    }

    private fun createShell(density: Float) {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24 * density
            setColor(Color.parseColor("#EE0F172A"))
            setStroke((1f * density).toInt(), Color.parseColor("#6693C5FD"))
        }

        val msg = TextView(service).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            paint.isFakeBoldText = true
            isSingleLine = true
        }

        val actions = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * density).toInt(), 0, 0, 0)
        }

        val container = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(
                (16 * density).toInt(),
                (10 * density).toInt(),
                (12 * density).toInt(),
                (10 * density).toInt(),
            )
            elevation = 8 * density
            addView(msg)
            addView(actions)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (52 * density).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val added = runCatching {
            wm.addView(container, params)
            true
        }.getOrDefault(false)

        if (added) {
            rootView = container
            messageView = msg
            actionContainer = actions
        }
    }

    private fun makeButton(
        label: String,
        textColor: Int,
        density: Float,
        onClick: () -> Unit,
    ): TextView {
        return TextView(service).apply {
            text = label
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            paint.isFakeBoldText = true
            setPadding((8 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
            setOnClickListener { onClick() }
        }
    }

    private fun cancelAutoDismiss() {
        dismissRunnable?.let { handler.removeCallbacks(it) }
        dismissRunnable = null
    }
}
