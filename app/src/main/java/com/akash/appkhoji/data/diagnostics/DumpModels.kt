package com.akash.appkhoji.data.diagnostics

import kotlinx.serialization.Serializable

@Serializable
data class NodeTreeDump(
    val schemaVersion: Int = 1,
    val captureTag: String = "manual",
    val capturedAtMillis: Long,
    val capturedAtIso: String,
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val miOsVersion: String,
    val miuiVersion: String,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val densityDpi: Int,
    val density: Float,
    val statusBarHeightPx: Int,
    val navigationBarHeightPx: Int,
    val activePackageName: String? = null,
    val activeClassName: String? = null,
    val activeWindowTitle: String? = null,
    val windows: List<WindowDump> = emptyList(),
    val summary: DumpSummary = DumpSummary(),
)

@Serializable
data class WindowDump(
    val id: Int,
    val type: String,
    val title: String? = null,
    val layer: Int = 0,
    val isActive: Boolean = false,
    val isFocused: Boolean = false,
    val isAccessibilityFocused: Boolean = false,
    val boundsInScreen: BoundsDump,
    val packageName: String? = null,
    val root: NodeDump? = null,
)

@Serializable
data class BoundsDump(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

@Serializable
data class NodeDump(
    val className: String? = null,
    val packageName: String? = null,
    val viewIdResourceName: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val stateDescription: String? = null,
    val hintText: String? = null,
    val boundsInScreen: BoundsDump,
    val isVisibleToUser: Boolean = false,
    val isImportantForAccessibility: Boolean = false,
    val isClickable: Boolean = false,
    val isLongClickable: Boolean = false,
    val isScrollable: Boolean = false,
    val isFocusable: Boolean = false,
    val isEnabled: Boolean = true,
    val isSelected: Boolean = false,
    val drawingOrder: Int = 0,
    val childCountReported: Int = 0,
    val truncated: Boolean = false,
    val children: List<NodeDump> = emptyList(),
)

@Serializable
data class DumpSummary(
    val totalWindows: Int = 0,
    val totalNodes: Int = 0,
    val visibleNodes: Int = 0,
    val clickableNodes: Int = 0,
    val scrollableNodes: Int = 0,
    val nodesWithTextOrDesc: Int = 0,
    val nodesWithViewId: Int = 0,
    val distinctViewIds: List<String> = emptyList(),
    val sampleLabels: List<String> = emptyList(),
)

data class DumpFileInfo(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val summary: DumpSummary? = null,
    val captureTag: String = "manual",
    val activePackageName: String? = null,
)
