package com.akash.appkhoji.domain.launcher

/**
 * Parses real Xiaomi HyperOS / MIUI launcher node trees (`com.miui.home`) and
 * falls back gracefully to generic heuristics for POCO launcher (`com.mi.android.globallauncher`).
 */
object LauncherTreeParser {
    const val WORKSPACE_ID = "com.miui.home:id/workspace"
    const val HOTSEAT_ID = "com.miui.home:id/hotseat_content_screen"
    const val FOLDER_CLING_ID = "com.miui.home:id/folder_cling"
    const val FOLDER_ID = "com.miui.home:id/folder"
    const val FOLDER_GRID_ID = "com.miui.home:id/folder_grid_view"
    const val FOLDER_TITLE_ID = "com.miui.home:id/title"
    const val ICON_TITLE_ID = "com.miui.home:id/icon_title"
    const val PREVIEW_CONTAINER_ID = "com.miui.home:id/preview_icons_container"
    const val WIDGET_CONTAINER_ID = "com.miui.home:id/widget_container"
    const val CLEAR_BODY_ID = "com.miui.home:id/clear_content_body"

    private val pageIndicatorRegex = Regex("""(?:Page|পেজ)\s+(\d+)\s+(?:of|এর)\s+(\d+)""", RegexOption.IGNORE_CASE)
    private val dotScreenRegex = Regex("""^(\d+)\s+screen$""", RegexOption.IGNORE_CASE)

    fun isFolderOpen(root: LauncherNode): Boolean {
        return findFirstById(root, FOLDER_CLING_ID) != null ||
            findFirstById(root, FOLDER_GRID_ID) != null ||
            findFirstById(root, FOLDER_ID) != null
    }

    fun getOpenFolderName(root: LauncherNode): String? {
        val folderNode = findFirstById(root, FOLDER_ID) ?: return null
        val titleNode = findFirstById(folderNode, FOLDER_TITLE_ID)
        return titleNode?.text?.trim()?.takeIf { it.isNotEmpty() }
            ?: folderNode.contentDescription?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun getOpenFolderGridBounds(root: LauncherNode): ScreenRect? {
        return findFirstById(root, FOLDER_GRID_ID)?.bounds?.takeIf { !it.isEmpty }
    }

    fun parsePageIndicator(root: LauncherNode): PageIndicatorInfo? {
        val seekBar = findFirst(root) { node ->
            node.className?.endsWith("SeekBar") == true &&
                node.contentDescription?.let { pageIndicatorRegex.containsMatchIn(it) } == true
        } ?: findFirst(root) { node ->
            node.contentDescription?.let { pageIndicatorRegex.containsMatchIn(it) } == true
        } ?: return null

        val match = pageIndicatorRegex.find(seekBar.contentDescription.orEmpty()) ?: return null
        val current = match.groupValues[1].toIntOrNull() ?: return null
        val total = match.groupValues[2].toIntOrNull() ?: return null

        val dots = linkedMapOf<Int, LauncherNode>()
        walk(seekBar) { node ->
            val desc = node.contentDescription ?: return@walk
            val dotMatch = dotScreenRegex.matchEntire(desc.trim()) ?: return@walk
            val pageNum = dotMatch.groupValues[1].toIntOrNull() ?: return@walk
            if (node.isClickable && node.isVisibleToUser) {
                dots[pageNum] = node
            }
        }

        return PageIndicatorInfo(
            currentPage = current,
            totalPages = total,
            clickableDots = dots,
        )
    }

    /**
     * HyperOS 3 keeps all home pages inside `com.miui.home:id/workspace` simultaneously.
     * Returns the 1-based page indices whose subtree contains a matching app icon label.
     */
    fun peekPagesContainingLabel(root: LauncherNode, targetLabel: String): List<Int> {
        val workspace = findFirstById(root, WORKSPACE_ID) ?: return emptyList()
        val matchingPages = mutableListOf<Int>()
        var pageIndex = 0
        for (child in workspace.children) {
            if (child.className?.endsWith("SeekBar") == true) continue
            pageIndex++
            var foundOnPage = false
            walk(child) { node ->
                if (foundOnPage) return@walk
                if (isWidgetSubtree(node)) return@walk
                val cls = node.className.orEmpty()
                val isIconCandidate = (node.isClickable && (cls.endsWith("TextView") || cls.endsWith("ImageView"))) ||
                    node.viewId == CLEAR_BODY_ID
                if (isIconCandidate && LabelNormalizer.labelScore(node.cleanIconLabel, targetLabel) >= 90) {
                    foundOnPage = true
                }
            }
            if (foundOnPage) matchingPages.add(pageIndex)
        }
        return matchingPages
    }

    /**
     * Computes a lightweight text signature of the currently visible page or open folder.
     * When a folder is open, includes coarse vertical positions so scroll steps are detected accurately.
     */
    fun visiblePageSignature(root: LauncherNode): String {
        if (isFolderOpen(root)) {
            return folderScrollSignature(root)
        }
        val indicator = parsePageIndicator(root)
        val labels = mutableListOf<String>()
        val scopeNode = findFirstById(root, WORKSPACE_ID) ?: root
        walk(scopeNode) { node ->
            if (!node.isVisibleToUser) return@walk
            if (node.isClickable && !node.cleanIconLabel.isNullOrBlank()) {
                val clean = LabelNormalizer.normalize(node.cleanIconLabel)
                if (clean.isNotEmpty() && !dotScreenRegex.matches(clean) && labels.size < 16) {
                    labels.add(clean)
                }
            }
        }
        return "p=${indicator?.currentPage ?: "?"}|${labels.joinToString(",")}"
    }

    /**
     * Signature for an open folder viewport capturing both visible labels and coarse Y/X buckets.
     * Changes on every real scroll step and stabilizes once the bottom/end of the folder is reached.
     */
    fun folderScrollSignature(root: LauncherNode): String {
        val folderName = getOpenFolderName(root).orEmpty()
        val grid = findFirstById(root, FOLDER_GRID_ID) ?: findFirstById(root, FOLDER_ID) ?: root
        val items = mutableListOf<String>()
        walk(grid) { node ->
            if (!node.isVisibleToUser || node.bounds.isEmpty) return@walk
            if (node.isClickable && node.className?.endsWith("TextView") == true) {
                val clean = LabelNormalizer.normalize(node.cleanIconLabel)
                if (clean.isNotEmpty()) {
                    val yBucket = node.bounds.top / 40
                    val xBucket = node.bounds.left / 40
                    items.add("$clean@$xBucket:$yBucket")
                }
            }
        }
        return "f=$folderName|${items.joinToString(",")}"
    }

    /**
     * Returns true if the icon is comfortably visible inside the folder grid viewport
     * (not clipped to a sliver at the top or bottom scroll edge).
     */
    fun isIconComfortablyVisible(iconBounds: ScreenRect, gridBounds: ScreenRect?): Boolean {
        if (iconBounds.isEmpty) return false
        if (gridBounds == null || gridBounds.isEmpty) return true
        val minExpectedHeight = (gridBounds.width / 3f * 0.55f).toInt().coerceAtLeast(80)
        val visibleTop = maxOf(iconBounds.top, gridBounds.top)
        val visibleBottom = minOf(iconBounds.bottom, gridBounds.bottom)
        return (visibleBottom - visibleTop) >= minExpectedHeight
    }

    fun findScrollableNodeInFolder(root: LauncherNode): LauncherNode? {
        val grid = findFirstById(root, FOLDER_GRID_ID)
        if (grid != null && grid.isScrollable) return grid
        val folder = findFirstById(root, FOLDER_ID) ?: return null
        return findFirst(folder) { it.isScrollable && it.viewId != WORKSPACE_ID }
    }

    fun countVisibleFolderIcons(root: LauncherNode): Int {
        val grid = findFirstById(root, FOLDER_GRID_ID) ?: return 0
        var count = 0
        walk(grid) { node ->
            if (node.isVisibleToUser &&
                !node.bounds.isEmpty &&
                node.isClickable &&
                node.className?.endsWith("TextView") == true &&
                !node.bestLabel.isNullOrBlank()
            ) {
                count++
            }
        }
        return count
    }

    /**
     * Prevents accidental taps/launches on small non-scrollable folders (like a 7-icon "System App" folder).
     * Scroll is only attempted when the folder actually exposes a scrollable container OR when the viewport
     * is full (>= 12 icons in a 3-column HyperOS folder grid).
     */
    fun shouldAttemptFolderScroll(root: LauncherNode): Boolean {
        if (findScrollableNodeInFolder(root) != null) return true
        return countVisibleFolderIcons(root) >= 12
    }

    /**
     * Returns true only when an open folder genuinely has a horizontal page indicator (e.g. SeekBar).
     * Never guess-swipe horizontally across app icons without this signal.
     */
    fun hasHorizontalFolderPager(root: LauncherNode): Boolean {
        val folder = findFirstById(root, FOLDER_ID) ?: return false
        return findFirst(folder) { node ->
            node.className?.endsWith("SeekBar") == true && node.isVisibleToUser
        } != null
    }

    /**
     * Searches ONLY visible nodes in the currently open folder, visible workspace page,
     * visible large-folder mini icons, and visible dock for the best matching target app label.
     */
    fun findVisibleMatch(
        root: LauncherNode,
        targetLabel: String,
    ): FoundNodeMatch? = findAllVisibleMatches(root, targetLabel).firstOrNull()

    /**
     * Returns ALL visible matching icons (supports Dual Apps / same-named duplicates on the same page or folder).
     */
    fun findAllVisibleMatches(
        root: LauncherNode,
        targetLabel: String,
    ): List<FoundNodeMatch> {
        if (isFolderOpen(root)) {
            val folderGrid = findFirstById(root, FOLDER_GRID_ID) ?: root
            val folderName = getOpenFolderName(root)
            return findAllIconsInContainer(
                container = folderGrid,
                targetLabel = targetLabel,
                isInDock = false,
                isInFolder = true,
                folderName = folderName,
            )
        }

        val matches = mutableListOf<FoundNodeMatch>()
        val hotseat = findFirstById(root, HOTSEAT_ID)
        if (hotseat != null) {
            matches.addAll(
                findAllIconsInContainer(
                    container = hotseat,
                    targetLabel = targetLabel,
                    isInDock = true,
                    isInFolder = false,
                    folderName = null,
                ),
            )
        }

        val workspace = findFirstById(root, WORKSPACE_ID) ?: root
        matches.addAll(
            findAllIconsInContainer(
                container = workspace,
                targetLabel = targetLabel,
                isInDock = false,
                isInFolder = false,
                folderName = null,
            ),
        )
        return matches
    }

    /**
     * Lists all visible collapsed/large folders on the current page so the navigator can open them safely.
     */
    fun listVisibleFolders(
        root: LauncherNode,
        screenWidth: Int,
    ): List<FolderCandidate> {
        val workspace = findFirstById(root, WORKSPACE_ID) ?: return emptyList()
        val normalCellMaxWidth = (screenWidth * 0.30f).toInt().coerceAtLeast(1)
        val folders = mutableListOf<FolderCandidate>()

        fun visit(node: LauncherNode) {
            if (!node.isVisibleToUser) return
            if (node.viewId == WIDGET_CONTAINER_ID || node.viewId == HOTSEAT_ID) return
            if (node.className?.endsWith("SeekBar") == true) return

            val isFolderContainer = node.isClickable &&
                node.className?.endsWith("RelativeLayout") == true &&
                node.viewId != CLEAR_BODY_ID &&
                !node.bounds.isEmpty &&
                hasFolderStructure(node)

            if (isFolderContainer) {
                val titleNode = findFirstById(node, ICON_TITLE_ID)
                val name = titleNode?.text?.trim()?.takeIf { it.isNotEmpty() }
                    ?: node.contentDescription?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "Folder"
                val isLarge = node.bounds.width > normalCellMaxWidth
                val tapBounds = if (isLarge && titleNode != null && !titleNode.bounds.isEmpty) {
                    // Safe tap area on HyperOS 3 Large Folders: tap title strip to open without launching an app!
                    titleNode.bounds
                } else {
                    node.bounds
                }
                val miniIcons = if (isLarge) {
                    buildList {
                        walk(node) { ch ->
                            if (ch !== node &&
                                ch.isVisibleToUser &&
                                ch.isClickable &&
                                ch.className?.endsWith("ImageView") == true &&
                                !ch.contentDescription.isNullOrBlank() &&
                                !ch.bounds.isEmpty
                            ) {
                                add(ch)
                            }
                        }
                    }
                } else {
                    emptyList()
                }
                folders.add(
                    FolderCandidate(
                        containerNode = node,
                        name = name,
                        tapBounds = tapBounds,
                        isLargeFolder = isLarge,
                        miniIcons = miniIcons,
                    ),
                )
                return
            }

            node.children.forEach(::visit)
        }

        visit(workspace)
        return folders
    }

    private fun findAllIconsInContainer(
        container: LauncherNode,
        targetLabel: String,
        isInDock: Boolean,
        isInFolder: Boolean,
        folderName: String?,
    ): List<FoundNodeMatch> {
        val scored = mutableListOf<Pair<Int, FoundNodeMatch>>()

        fun visit(node: LauncherNode, parentFolderName: String?, insideLargeFolder: Boolean) {
            if (!node.isVisibleToUser) return
            if (node.viewId == WIDGET_CONTAINER_ID) return
            if (node.className?.endsWith("SeekBar") == true) return

            val cls = node.className.orEmpty()
            val isFolderContainer = !isInFolder &&
                node.isClickable &&
                cls.endsWith("RelativeLayout") &&
                hasFolderStructure(node)

            if (isFolderContainer) {
                val fName = findFirstById(node, ICON_TITLE_ID)?.text?.trim()?.takeIf { it.isNotEmpty() }
                    ?: node.contentDescription?.trim()?.takeIf { it.isNotEmpty() }
                // Recurse ONLY to inspect Large Folder clickable mini-icons!
                val isLarge = node.children.any { hasClickableMiniIcon(it) }
                if (isLarge) {
                    node.children.forEach { visit(it, fName, true) }
                }
                return
            }

            // Regular icon (TextView), Cleaner shortcut (clear_content_body), or Large Folder mini-icon (ImageView)
            val isIconCandidate = !node.bounds.isEmpty && (
                (node.isClickable && cls.endsWith("TextView")) ||
                    (insideLargeFolder && node.isClickable && cls.endsWith("ImageView")) ||
                    node.viewId == CLEAR_BODY_ID
                )

            if (isIconCandidate) {
                val candidateLabel = node.cleanIconLabel
                val score = LabelNormalizer.labelScore(candidateLabel, targetLabel)
                if (score > 0 && candidateLabel != null) {
                    scored.add(
                        score to FoundNodeMatch(
                            node = node,
                            label = LabelNormalizer.normalize(candidateLabel),
                            bounds = node.bounds,
                            isInDock = isInDock,
                            isInFolder = isInFolder || insideLargeFolder,
                            folderName = parentFolderName ?: folderName,
                            isLargeFolderMiniIcon = insideLargeFolder,
                            exactLabelMatch = score >= 90,
                        ),
                    )
                }
                return
            }

            node.children.forEach { visit(it, parentFolderName, insideLargeFolder) }
        }

        visit(container, folderName, false)
        return scored.sortedByDescending { it.first }.map { it.second }
    }

    private fun hasFolderStructure(node: LauncherNode): Boolean {
        if (findFirstById(node, PREVIEW_CONTAINER_ID) != null) return true
        return node.children.any { hasClickableMiniIcon(it) }
    }

    private fun hasClickableMiniIcon(node: LauncherNode): Boolean {
        if (node.isClickable && node.className?.endsWith("ImageView") == true && !node.contentDescription.isNullOrBlank()) {
            return true
        }
        return node.children.any(::hasClickableMiniIcon)
    }

    private fun isWidgetSubtree(node: LauncherNode): Boolean {
        return node.viewId == WIDGET_CONTAINER_ID
    }

    fun findFirstById(root: LauncherNode, viewId: String): LauncherNode? =
        findFirst(root) { it.viewId == viewId }

    fun findFirst(root: LauncherNode, predicate: (LauncherNode) -> Boolean): LauncherNode? {
        if (predicate(root)) return root
        for (ch in root.children) {
            val found = findFirst(ch, predicate)
            if (found != null) return found
        }
        return null
    }

    fun walk(root: LauncherNode, action: (LauncherNode) -> Unit) {
        action(root)
        for (ch in root.children) {
            walk(ch, action)
        }
    }
}
