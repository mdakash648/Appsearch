package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.akash.appkhoji.domain.launcher.DualBadgeDetector
import com.akash.appkhoji.domain.launcher.LauncherDriver
import com.akash.appkhoji.domain.launcher.LauncherNode
import com.akash.appkhoji.domain.launcher.LauncherSnapshot
import com.akash.appkhoji.domain.launcher.LauncherTreeParser
import com.akash.appkhoji.domain.launcher.ScreenRect
import com.akash.appkhoji.domain.model.AppInfoConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Android AccessibilityService implementation of [LauncherDriver].
 * Uses event-driven waits (window/content events with timeouts) and dispatchGesture percentage swipes.
 */
class AccessibilityLauncherDriver(
    private val service: AccessibilityService,
    private val uiChangeEvents: SharedFlow<Unit>,
    private val isCancelledProvider: () -> Boolean,
    private val swipeDurationMs: Long = 260L,
    private val dualBadgeDetector: DualBadgeDetector? = null,
) : LauncherDriver {

    private var nodeCache: MutableMap<Int, AccessibilityNodeInfo> = mutableMapOf()
    private var nextId = 1

    override val screenWidth: Int
        get() = realScreenSize().first

    override val screenHeight: Int
        get() = realScreenSize().second

    override val isCancelled: Boolean
        get() = isCancelledProvider()

    override suspend fun pressHome(): Boolean {
        return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }

    override suspend fun pressBack(): Boolean {
        return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    }

    override suspend fun waitForLauncher(timeoutMs: Long): LauncherSnapshot? {
        return withTimeoutOrNull(timeoutMs) {
            while (!isCancelled) {
                val snap = currentSnapshot()
                if (snap != null && snap.isLauncher && snap.root != null) {
                    return@withTimeoutOrNull snap
                }
                withTimeoutOrNull(180L) { uiChangeEvents.first() }
            }
            null
        }
    }

    override suspend fun currentSnapshot(): LauncherSnapshot? = withContext(Dispatchers.IO) {
        val ownPkg = service.packageName
        val windows = runCatching { service.windows }.getOrNull().orEmpty()

        // IMPORTANT: On HyperOS 3, com.miui.home ALSO owns a tiny 61px TYPE_SYSTEM gesture-bar window
        // (id=5144, 1 empty node) that appears BEFORE the real TYPE_APPLICATION launcher window (id=5145).
        // Always filter for TYPE_APPLICATION and prefer the active / largest-area window!
        val launcherAppWindows = windows.filter { w ->
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) return@filter false
            val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull()
            pkg != null && pkg != ownPkg && AppInfoConstants.isSupportedLauncher(pkg)
        }
        val appWindow = launcherAppWindows.maxByOrNull { w ->
            val r = Rect().also { w.getBoundsInScreen(it) }
            val area = r.width().toLong() * r.height().toLong()
            (if (w.isActive) 1_000_000_000L else 0L) + area
        } ?: windows.firstOrNull { w ->
            w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                w.isActive &&
                runCatching { w.root?.packageName?.toString() }.getOrNull() != ownPkg
        }

        val rootInfo = appWindow?.let { runCatching { it.root }.getOrNull() }
            ?: runCatching { service.rootInActiveWindow }.getOrNull()?.takeIf {
                it.packageName?.toString() != ownPkg
            }
            ?: return@withContext null

        val pkg = rootInfo.packageName?.toString()
        val newCache = mutableMapOf<Int, AccessibilityNodeInfo>()
        var counter = 0
        val converted = convertNode(rootInfo, depth = 0, newCache = newCache, countRef = { ++counter })
        nodeCache = newCache

        LauncherSnapshot(packageName = pkg, root = converted)
    }

    override suspend fun swipeNextPage(): Boolean {
        val (w, h) = realScreenSize()
        return dispatchSwipe(
            startX = w * 0.82f,
            startY = h * 0.48f,
            endX = w * 0.18f,
            endY = h * 0.48f,
            durationMs = swipeDurationMs,
        )
    }

    override suspend fun swipePreviousPage(): Boolean {
        val (w, h) = realScreenSize()
        return dispatchSwipe(
            startX = w * 0.18f,
            startY = h * 0.48f,
            endX = w * 0.82f,
            endY = h * 0.48f,
            durationMs = swipeDurationMs,
        )
    }

    override suspend fun scrollFolderDown(folderGridBounds: ScreenRect?, scrollableNode: LauncherNode?): Boolean {
        if (isCancelled) return false

        // 1. Prefer Accessibility ACTION_SCROLL_FORWARD first: ZERO touch injection,
        //    so it is 100% impossible to accidentally tap or launch an app inside the folder!
        if (scrollableNode != null) {
            val info = nodeCache[scrollableNode.id]
            if (info != null) {
                val scrolled = runCatching { info.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }
                    .getOrDefault(false)
                if (scrolled) return true
            }
        }

        // 2. Fallback: vertical drag ONLY when called on a genuinely full/scrollable folder.
        val (w, h) = realScreenSize()
        val (cx, startY, endY) = if (folderGridBounds != null && !folderGridBounds.isEmpty && folderGridBounds.height > 250) {
            Triple(
                folderGridBounds.centerX.toFloat(),
                folderGridBounds.bottom - folderGridBounds.height * 0.14f,
                folderGridBounds.top + folderGridBounds.height * 0.18f,
            )
        } else {
            Triple(w * 0.50f, h * 0.66f, h * 0.34f)
        }
        val duration = swipeDurationMs.coerceIn(220L, 380L)
        return dispatchSwipe(
            startX = cx,
            startY = startY,
            endX = cx,
            endY = endY,
            durationMs = duration,
        )
    }

    override suspend fun swipeFolderHorizontalNext(folderGridBounds: ScreenRect?): Boolean {
        if (isCancelled) return false
        val (w, h) = realScreenSize()
        val (cy, startX, endX) = if (folderGridBounds != null && !folderGridBounds.isEmpty && folderGridBounds.width > 200) {
            Triple(
                folderGridBounds.centerY.toFloat(),
                folderGridBounds.right - folderGridBounds.width * 0.14f,
                folderGridBounds.left + folderGridBounds.width * 0.14f,
            )
        } else {
            Triple(h * 0.52f, w * 0.78f, w * 0.22f)
        }
        return dispatchSwipe(
            startX = startX,
            startY = cy,
            endX = endX,
            endY = cy,
            durationMs = swipeDurationMs.coerceIn(240L, 420L),
        )
    }

    override suspend fun tapBounds(bounds: ScreenRect): Boolean {
        if (bounds.isEmpty || isCancelled) return false
        val path = Path().apply {
            moveTo(bounds.centerX.toFloat(), bounds.centerY.toFloat())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAwait(gesture)
    }

    override suspend fun clickNode(node: LauncherNode): Boolean {
        if (isCancelled) return false
        val info = nodeCache[node.id] ?: return false
        return runCatching {
            info.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }.getOrDefault(false)
    }

    override suspend fun detectDualBadge(bounds: ScreenRect, isMiniIcon: Boolean): Boolean? {
        if (isCancelled) return null
        return dualBadgeDetector?.isDualBadged(bounds, isMiniIcon)
    }

    override suspend fun waitForTreeChange(previousSignature: String, timeoutMs: Long): LauncherSnapshot? {
        val prevPageToken = previousSignature.substringBefore('|')
        return withTimeoutOrNull(timeoutMs) {
            var settled: LauncherSnapshot? = null
            var changed = false
            while (!isCancelled) {
                withTimeoutOrNull(90L) { uiChangeEvents.first() }
                val snap = currentSnapshot() ?: continue
                if (!snap.isLauncher || snap.isAppVault) {
                    return@withTimeoutOrNull snap
                }
                val root = snap.root ?: continue
                val sig = LauncherTreeParser.visiblePageSignature(root)
                if (sig != previousSignature) {
                    // Fast path: if the page number in SeekBar changed cleanly, return quickly!
                    val newPageToken = sig.substringBefore('|')
                    if (newPageToken.startsWith("p=") && prevPageToken.startsWith("p=") && newPageToken != prevPageToken) {
                        withTimeoutOrNull(110L) { uiChangeEvents.first() }
                        return@withTimeoutOrNull currentSnapshot() ?: snap
                    }
                    if (changed) {
                        return@withTimeoutOrNull snap
                    }
                    changed = true
                    settled = snap
                    val extra = withTimeoutOrNull(120L) { uiChangeEvents.first() }
                    if (extra == null) {
                        return@withTimeoutOrNull currentSnapshot() ?: settled
                    }
                }
            }
            settled
        } ?: currentSnapshot()
    }

    private suspend fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
    ): Boolean {
        if (isCancelled) return false
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAwait(gesture)
    }

    private suspend fun dispatchGestureAwait(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val dispatched = runCatching {
                service.dispatchGesture(
                    gesture,
                    object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null,
                )
            }.getOrDefault(false)

            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }

    private fun convertNode(
        info: AccessibilityNodeInfo,
        depth: Int,
        newCache: MutableMap<Int, AccessibilityNodeInfo>,
        countRef: () -> Int,
    ): LauncherNode {
        val count = countRef()
        val id = nextId++
        newCache[id] = info
        val rect = Rect().also { info.getBoundsInScreen(it) }
        val maxDepth = 32
        val maxNodes = 1600
        val childCount = runCatching { info.childCount }.getOrDefault(0)
        val children = if (depth >= maxDepth || count >= maxNodes) {
            emptyList()
        } else {
            buildList {
                for (i in 0 until childCount) {
                    val ch = runCatching { info.getChild(i) }.getOrNull() ?: continue
                    add(convertNode(ch, depth + 1, newCache, countRef))
                }
            }
        }

        return LauncherNode(
            id = id,
            className = info.className?.toString(),
            packageName = info.packageName?.toString(),
            viewId = info.viewIdResourceName,
            text = info.text?.toString(),
            contentDescription = info.contentDescription?.toString(),
            bounds = ScreenRect(rect.left, rect.top, rect.right, rect.bottom),
            isVisibleToUser = runCatching { info.isVisibleToUser }.getOrDefault(false),
            isClickable = info.isClickable,
            isLongClickable = info.isLongClickable,
            isScrollable = info.isScrollable,
            children = children,
        )
    }

    private fun realScreenSize(): Pair<Int, Int> {
        val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = service.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }
}
