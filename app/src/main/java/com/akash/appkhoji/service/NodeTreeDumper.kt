package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.akash.appkhoji.data.diagnostics.BoundsDump
import com.akash.appkhoji.data.diagnostics.NodeDump
import com.akash.appkhoji.data.diagnostics.NodeTreeDump
import com.akash.appkhoji.data.diagnostics.WindowDump
import com.akash.appkhoji.domain.diagnostics.NodeTreeAnalyzer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures the active window and all interactive windows' accessibility node trees for Phase 1 diagnostics.
 * Never logs screen text. Strictly invoked only when the user taps the Diagnostics capture button.
 */
object NodeTreeDumper {
    private const val MAX_DEPTH = 40
    private const val MAX_NODES_PER_WINDOW = 2500

    fun capture(
        service: AccessibilityService,
        captureTag: String,
        activePackageHint: String?,
        activeClassHint: String?,
    ): NodeTreeDump {
        val now = System.currentTimeMillis()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date(now))
        val metrics = readScreenMetrics(service)

        val ownPackage = service.packageName
        val windowDumps = mutableListOf<WindowDump>()
        var activeTitle: String? = null
        var activePackage: String? = null

        val interactiveWindows = runCatching { service.windows }.getOrNull().orEmpty()
        for (window in interactiveWindows) {
            val root = runCatching { window.root }.getOrNull()
            val pkg = root?.packageName?.toString()
            if (pkg == ownPackage) {
                continue
            }

            val counter = NodeCounter()
            val rootDump = root?.let { dumpNode(it, depth = 0, counter = counter) }
            val bounds = Rect().also { window.getBoundsInScreen(it) }
            val title = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                window.title?.toString()
            } else {
                null
            }

            if (window.isActive) {
                activeTitle = title
                activePackage = pkg
            }

            windowDumps.add(
                WindowDump(
                    id = window.id,
                    type = windowTypeName(window.type),
                    title = title,
                    layer = window.layer,
                    isActive = window.isActive,
                    isFocused = window.isFocused,
                    isAccessibilityFocused = window.isAccessibilityFocused,
                    boundsInScreen = bounds.toDump(),
                    packageName = pkg,
                    root = rootDump,
                ),
            )
        }

        // Fallback if service.windows did not return the active window root.
        if (windowDumps.isEmpty()) {
            val fallbackRoot = runCatching { service.rootInActiveWindow }.getOrNull()
            if (fallbackRoot != null && fallbackRoot.packageName?.toString() != ownPackage) {
                val counter = NodeCounter()
                val bounds = Rect().also { fallbackRoot.getBoundsInScreen(it) }
                activePackage = fallbackRoot.packageName?.toString()
                windowDumps.add(
                    WindowDump(
                        id = -1,
                        type = "ACTIVE_FALLBACK",
                        title = null,
                        layer = 0,
                        isActive = true,
                        isFocused = true,
                        isAccessibilityFocused = false,
                        boundsInScreen = bounds.toDump(),
                        packageName = activePackage,
                        root = dumpNode(fallbackRoot, depth = 0, counter = counter),
                    ),
                )
            }
        }

        val summary = NodeTreeAnalyzer.summarize(windowDumps)

        return NodeTreeDump(
            captureTag = captureTag,
            capturedAtMillis = now,
            capturedAtIso = iso,
            deviceManufacturer = Build.MANUFACTURER.orEmpty(),
            deviceModel = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            miOsVersion = readSystemProp("ro.mi.os.version.name"),
            miuiVersion = readSystemProp("ro.miui.ui.version.name"),
            screenWidthPx = metrics.widthPx,
            screenHeightPx = metrics.heightPx,
            densityDpi = metrics.densityDpi,
            density = metrics.density,
            statusBarHeightPx = metrics.statusBarHeightPx,
            navigationBarHeightPx = metrics.navigationBarHeightPx,
            activePackageName = activePackage ?: activePackageHint,
            activeClassName = activeClassHint,
            activeWindowTitle = activeTitle,
            windows = windowDumps,
            summary = summary,
        )
    }

    private fun dumpNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        counter: NodeCounter,
    ): NodeDump {
        counter.count++
        val bounds = Rect().also { node.getBoundsInScreen(it) }
        val reportedChildCount = runCatching { node.childCount }.getOrDefault(0)
        val shouldStop = depth >= MAX_DEPTH || counter.count >= MAX_NODES_PER_WINDOW

        val children = if (shouldStop) {
            emptyList()
        } else {
            buildList {
                for (i in 0 until reportedChildCount) {
                    if (counter.count >= MAX_NODES_PER_WINDOW) break
                    val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                    add(dumpNode(child, depth + 1, counter))
                }
            }
        }

        val stateDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            node.stateDescription?.toString()
        } else {
            null
        }

        return NodeDump(
            className = node.className?.toString(),
            packageName = node.packageName?.toString(),
            viewIdResourceName = node.viewIdResourceName,
            text = node.text?.toString(),
            contentDescription = node.contentDescription?.toString(),
            stateDescription = stateDesc,
            hintText = node.hintText?.toString(),
            boundsInScreen = bounds.toDump(),
            isVisibleToUser = runCatching { node.isVisibleToUser }.getOrDefault(false),
            isImportantForAccessibility = runCatching { node.isImportantForAccessibility }.getOrDefault(false),
            isClickable = node.isClickable,
            isLongClickable = node.isLongClickable,
            isScrollable = node.isScrollable,
            isFocusable = node.isFocusable,
            isEnabled = node.isEnabled,
            isSelected = node.isSelected,
            drawingOrder = node.drawingOrder,
            childCountReported = reportedChildCount,
            truncated = shouldStop && reportedChildCount > 0,
            children = children,
        )
    }

    private fun Rect.toDump() = BoundsDump(left = left, top = top, right = right, bottom = bottom)

    private fun windowTypeName(type: Int): String = when (type) {
        AccessibilityWindowInfo.TYPE_APPLICATION -> "APPLICATION"
        AccessibilityWindowInfo.TYPE_INPUT_METHOD -> "INPUT_METHOD"
        AccessibilityWindowInfo.TYPE_SYSTEM -> "SYSTEM"
        AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY -> "ACCESSIBILITY_OVERLAY"
        AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER -> "SPLIT_SCREEN_DIVIDER"
        else -> "UNKNOWN_$type"
    }

    private data class ScreenMetrics(
        val widthPx: Int,
        val heightPx: Int,
        val densityDpi: Int,
        val density: Float,
        val statusBarHeightPx: Int,
        val navigationBarHeightPx: Int,
    )

    private fun readScreenMetrics(context: Context): ScreenMetrics {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = context.resources.displayMetrics
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val windowMetrics = wm.currentWindowMetrics
            val bounds = windowMetrics.bounds
            val insets = windowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars(),
            )
            val statusInsets = windowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars(),
            )
            val navInsets = windowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.navigationBars(),
            )
            ScreenMetrics(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                densityDpi = dm.densityDpi,
                density = dm.density,
                statusBarHeightPx = statusInsets.top.takeIf { it > 0 } ?: insets.top,
                navigationBarHeightPx = navInsets.bottom.takeIf { it > 0 } ?: insets.bottom,
            )
        } else {
            val realMetrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(realMetrics)
            val statusRes = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            val navRes = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
            ScreenMetrics(
                widthPx = realMetrics.widthPixels,
                heightPx = realMetrics.heightPixels,
                densityDpi = realMetrics.densityDpi,
                density = realMetrics.density,
                statusBarHeightPx = if (statusRes > 0) context.resources.getDimensionPixelSize(statusRes) else 0,
                navigationBarHeightPx = if (navRes > 0) context.resources.getDimensionPixelSize(navRes) else 0,
            )
        }
    }

    private fun readSystemProp(key: String): String {
        return runCatching {
            val clazz = Class.forName("android.os.SystemProperties")
            val method = clazz.getMethod("get", String::class.java, String::class.java)
            (method.invoke(null, key, "") as? String).orEmpty()
        }.getOrDefault("")
    }

    private class NodeCounter(var count: Int = 0)
}
