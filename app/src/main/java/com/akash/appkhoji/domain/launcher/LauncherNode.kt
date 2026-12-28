package com.akash.appkhoji.domain.launcher

/**
 * Platform-independent representation of a launcher accessibility node.
 * Allows unit testing tree parsing, grid math, and navigation logic without Android APIs.
 */
data class ScreenRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = left + width / 2
    val centerY: Int get() = top + height / 2
    val isEmpty: Boolean get() = width == 0 || height == 0
}

data class LauncherNode(
    val id: Int = 0,
    val className: String? = null,
    val packageName: String? = null,
    val viewId: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val bounds: ScreenRect = ScreenRect(0, 0, 0, 0),
    val isVisibleToUser: Boolean = false,
    val isClickable: Boolean = false,
    val isLongClickable: Boolean = false,
    val isScrollable: Boolean = false,
    val children: List<LauncherNode> = emptyList(),
) {
    val bestLabel: String?
        get() = contentDescription?.takeIf { it.isNotBlank() }
            ?: text?.takeIf { it.isNotBlank() }
}

data class PageIndicatorInfo(
    val currentPage: Int,
    val totalPages: Int,
    val clickableDots: Map<Int, LauncherNode>,
)

data class FoundNodeMatch(
    val node: LauncherNode,
    val label: String,
    val bounds: ScreenRect,
    val isInDock: Boolean,
    val isInFolder: Boolean,
    val folderName: String? = null,
    val isLargeFolderMiniIcon: Boolean = false,
    val exactLabelMatch: Boolean = true,
)

data class FolderCandidate(
    val containerNode: LauncherNode,
    val name: String,
    val tapBounds: ScreenRect,
    val isLargeFolder: Boolean,
    val miniIcons: List<LauncherNode> = emptyList(),
)
