package com.akash.appkhoji.domain.launcher

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource

/**
 * Walks all home pages, dock, collapsed folders, and large folders on Xiaomi launchers.
 * Scrolls inside every opened folder (vertical first, horizontal fallback) until the end is reached.
 * Records visible icon labels and grid coordinates without ever launching apps or touching widgets.
 */
class AutoScannerStateMachine(
    private val driver: LauncherDriver,
    private val installedApps: List<InstalledAppEntity>,
    private val existingLocations: List<AppLocationEntity>,
    private val gridRows: Int,
    private val gridColumns: Int,
    private val onProgress: (ScanProgress) -> Unit = {},
) {
    suspend fun scan(): ScanReviewResult {
        val now = System.currentTimeMillis()
        val rawEntries = mutableListOf<RawScannedEntry>()
        val seenKeys = mutableSetOf<String>()
        var pagesScanned = 0
        var foldersScanned = 0

        // Only run local in-memory Dual-badge pixel detection for apps that actually have a Dual twin installed!
        val dualLabels = installedApps
            .filter { it.isDualApp }
            .map { LabelNormalizer.normalize(it.label).lowercase() }
            .toSet()

        fun addRaw(entry: RawScannedEntry) {
            val clean = LabelNormalizer.normalize(entry.label)
            if (clean.isEmpty()) return
            val key = "${entry.area}|${entry.page}|${entry.folderName}|${entry.row}|${entry.column}|${clean.lowercase()}"
            if (seenKeys.add(key)) {
                rawEntries.add(entry.copy(label = clean))
            }
        }

        if (driver.isCancelled) {
            return buildReview(now, 0, 0, rawEntries, cancelled = true)
        }

        onProgress(ScanProgress.Starting)
        driver.pressHome()
        var snap = driver.waitForLauncher()
        if (snap == null || !snap.isLauncher) {
            return buildReview(now, 0, 0, rawEntries, cancelled = driver.isCancelled)
        }

        // Close any open folder first.
        snap.root?.let { root ->
            if (LauncherTreeParser.isFolderOpen(root)) {
                driver.pressBack()
                snap = driver.waitForTreeChange(LauncherTreeParser.visiblePageSignature(root)) ?: snap
            }
        }

        // Move to page 1.
        snap = goToFirstPage(snap)
        if (driver.isCancelled) {
            return buildReview(now, pagesScanned, foldersScanned, rawEntries, cancelled = true)
        }

        val visitedSignatures = mutableSetOf<String>()
        var dockScanned = false
        var fallbackPage = 1
        val maxPages = 24

        while (snap != null && fallbackPage <= maxPages) {
            if (driver.isCancelled) {
                return buildReview(now, pagesScanned, foldersScanned, rawEntries, cancelled = true)
            }
            if (!snap.isLauncher || snap.isAppVault) break
            val root = snap.root ?: break

            val indicator = LauncherTreeParser.parsePageIndicator(root)
            val currentPage = indicator?.currentPage ?: fallbackPage
            val totalPages = indicator?.totalPages
            val sig = LauncherTreeParser.visiblePageSignature(root)
            if (sig in visitedSignatures && fallbackPage > 1) break
            visitedSignatures.add(sig)

            pagesScanned++
            onProgress(ScanProgress.ScanningPage(currentPage, totalPages, rawEntries.size))

            // 1. Scan dock once
            if (!dockScanned) {
                collectDockIcons(root, dualLabels).forEach(::addRaw)
                dockScanned = true
            }

            // 2. Scan visible regular icons on this page (skipping widgets!)
            collectHomeIcons(root, currentPage, dualLabels).forEach(::addRaw)

            // 3. Scan folders on this page (large folder mini-icons + open & scroll every folder!)
            val folders = LauncherTreeParser.listVisibleFolders(root, driver.screenWidth)
            for (folder in folders) {
                if (driver.isCancelled) {
                    return buildReview(now, pagesScanned, foldersScanned, rawEntries, cancelled = true)
                }

                // Collect directly visible mini-icons inside large folders even if opening fails.
                val folderGridCell = GridMath.boundsToCell(
                    folder.containerNode.bounds,
                    GridMath.defaultHomeMetrics(driver.screenWidth, driver.screenHeight, gridRows, gridColumns),
                )
                for (mini in folder.miniIcons) {
                    val label = mini.bestLabel ?: continue
                    val norm = LabelNormalizer.normalize(label).lowercase()
                    val badge = if (norm in dualLabels) {
                        driver.detectDualBadge(mini.bounds, isMiniIcon = true)
                    } else {
                        null
                    }
                    addRaw(
                        RawScannedEntry(
                            label = label,
                            area = LocationArea.HOME,
                            page = currentPage,
                            row = folderGridCell.row,
                            column = folderGridCell.column,
                            folderName = folder.name,
                            folderPage = 1,
                            isLargeFolderMiniIcon = true,
                            detectedDualBadge = badge,
                        ),
                    )
                }

                // Tap safe bounds (title strip for large folders) to inspect & scroll full folder contents.
                onProgress(ScanProgress.ScanningFolder(folder.name, currentPage, rawEntries.size, scrollStep = 1))
                val beforeSig = LauncherTreeParser.visiblePageSignature(driver.currentSnapshot()?.root ?: root)
                if (driver.tapBounds(folder.tapBounds)) {
                    val afterSnap = driver.waitForTreeChange(beforeSig, timeoutMs = 1_100L)
                    if (afterSnap != null && !afterSnap.isLauncher) {
                        // Unexpected app launched — bounce back home cleanly!
                        driver.pressHome()
                        driver.waitForLauncher()
                        continue
                    }
                    val folderRoot = afterSnap?.root
                    if (folderRoot != null && LauncherTreeParser.isFolderOpen(folderRoot)) {
                        foldersScanned++
                        val scannedInFolder = scanOpenFolderWithScrolling(
                            initialRoot = folderRoot,
                            page = currentPage,
                            fallbackFolderName = folder.name,
                            foundBaseCount = rawEntries.size,
                            dualLabels = dualLabels,
                        )
                        scannedInFolder.forEach(::addRaw)

                        // Close folder cleanly before moving on.
                        val closingRoot = driver.currentSnapshot()?.root ?: folderRoot
                        if (LauncherTreeParser.isFolderOpen(closingRoot)) {
                            driver.pressBack()
                            driver.waitForTreeChange(
                                LauncherTreeParser.visiblePageSignature(closingRoot),
                                timeoutMs = 900L,
                            )
                        }
                    }
                }
            }

            if (totalPages != null && currentPage >= totalPages) break
            val prevSig = LauncherTreeParser.visiblePageSignature(driver.currentSnapshot()?.root ?: root)
            if (!driver.swipeNextPage()) break
            snap = driver.waitForTreeChange(prevSig, timeoutMs = 1_200L)
            fallbackPage++
        }

        return buildReview(now, pagesScanned, foldersScanned, rawEntries, cancelled = false)
    }

    /**
     * Scrolls through every viewport of an opened folder (vertical drag first; horizontal fallback
     * if the first vertical drag doesn't move). Deduplicates overlapping labels across scroll steps
     * while preserving genuine duplicate apps visible in the same viewport.
     */
    private suspend fun scanOpenFolderWithScrolling(
        initialRoot: LauncherNode,
        page: Int,
        fallbackFolderName: String,
        foundBaseCount: Int,
        dualLabels: Set<String>,
    ): List<RawScannedEntry> {
        val folderName = LauncherTreeParser.getOpenFolderName(initialRoot) ?: fallbackFolderName
        val recordedByLabel = mutableMapOf<String, Int>()
        val collected = mutableListOf<RawScannedEntry>()
        val visitedFolderSigs = mutableSetOf<String>()

        var curRoot: LauncherNode = initialRoot
        var scrollStep = 1
        var useHorizontalMode = false

        while (!driver.isCancelled && scrollStep <= MAX_FOLDER_SCROLLS) {
            if (!LauncherTreeParser.isFolderOpen(curRoot)) break
            val sig = LauncherTreeParser.folderScrollSignature(curRoot)
            if (sig in visitedFolderSigs && scrollStep > 1) break
            visitedFolderSigs.add(sig)

            val viewportIcons = collectOpenFolderIcons(curRoot, page, folderName, scrollStep, dualLabels)
            val countsThisStep = mutableMapOf<String, Int>()
            for (icon in viewportIcons) {
                val key = LabelNormalizer.normalize(icon.label).lowercase()
                val idxThisStep = (countsThisStep[key] ?: 0) + 1
                countsThisStep[key] = idxThisStep
                val alreadyRecorded = recordedByLabel[key] ?: 0
                if (idxThisStep > alreadyRecorded) {
                    recordedByLabel[key] = idxThisStep
                    collected.add(icon)
                }
            }

            onProgress(ScanProgress.ScanningFolder(folderName, page, foundBaseCount + collected.size, scrollStep))

            // NEVER inject scroll/swipe gestures into a small non-scrollable folder (prevents accidental icon launches!).
            if (!LauncherTreeParser.shouldAttemptFolderScroll(curRoot)) break

            val gridBounds = LauncherTreeParser.getOpenFolderGridBounds(curRoot)
            val scrollable = LauncherTreeParser.findScrollableNodeInFolder(curRoot)
            val hasHorizontalPager = LauncherTreeParser.hasHorizontalFolderPager(curRoot)
            val moved = if (useHorizontalMode && hasHorizontalPager) {
                driver.swipeFolderHorizontalNext(gridBounds)
            } else {
                driver.scrollFolderDown(gridBounds, scrollable)
            }
            if (!moved) break

            val nextSnap = driver.waitForTreeChange(sig, timeoutMs = 1_000L) ?: break
            if (!nextSnap.isLauncher) {
                // Unexpected launch during scroll gesture — bounce home and stop this folder.
                driver.pressHome()
                driver.waitForLauncher()
                break
            }
            val nextRoot = nextSnap.root ?: break
            if (!LauncherTreeParser.isFolderOpen(nextRoot)) break

            val nextSig = LauncherTreeParser.folderScrollSignature(nextRoot)
            if (nextSig == sig) {
                // Only attempt horizontal folder paging when a real pager indicator exists!
                if (scrollStep == 1 && !useHorizontalMode && hasHorizontalPager) {
                    useHorizontalMode = true
                    if (!driver.swipeFolderHorizontalNext(gridBounds)) break
                    val hSnap = driver.waitForTreeChange(sig, timeoutMs = 900L) ?: break
                    val hRoot = hSnap.root ?: break
                    if (!LauncherTreeParser.isFolderOpen(hRoot)) break
                    if (LauncherTreeParser.folderScrollSignature(hRoot) == sig) break
                    curRoot = hRoot
                    scrollStep++
                    continue
                }
                break
            }

            curRoot = nextRoot
            scrollStep++
        }

        return collected
    }

    private suspend fun collectDockIcons(root: LauncherNode, dualLabels: Set<String>): List<RawScannedEntry> {
        val hotseat = LauncherTreeParser.findFirstById(root, LauncherTreeParser.HOTSEAT_ID) ?: return emptyList()
        val dockMetrics = GridMath.defaultDockMetrics(driver.screenWidth, driver.screenHeight, gridColumns)
        val rawNodes = mutableListOf<LauncherNode>()
        LauncherTreeParser.walk(hotseat) { node ->
            if (!node.isVisibleToUser || node.bounds.isEmpty) return@walk
            if (node.isClickable && node.className?.endsWith("TextView") == true) {
                if (!node.cleanIconLabel.isNullOrBlank()) rawNodes.add(node)
            }
        }
        val result = mutableListOf<RawScannedEntry>()
        for (node in rawNodes) {
            val label = node.cleanIconLabel ?: continue
            val norm = LabelNormalizer.normalize(label).lowercase()
            val badge = if (norm in dualLabels) driver.detectDualBadge(node.bounds, isMiniIcon = false) else null
            val cell = GridMath.boundsToCell(node.bounds, dockMetrics)
            result.add(
                RawScannedEntry(
                    label = label,
                    area = LocationArea.DOCK,
                    page = 1,
                    row = 1,
                    column = cell.column,
                    detectedDualBadge = badge,
                ),
            )
        }
        return result
    }

    private suspend fun collectHomeIcons(root: LauncherNode, page: Int, dualLabels: Set<String>): List<RawScannedEntry> {
        val workspace = LauncherTreeParser.findFirstById(root, LauncherTreeParser.WORKSPACE_ID) ?: return emptyList()
        val metrics = GridMath.defaultHomeMetrics(driver.screenWidth, driver.screenHeight, gridRows, gridColumns)
        val pending = mutableListOf<Pair<String, ScreenRect>>()

        fun visit(node: LauncherNode) {
            if (!node.isVisibleToUser) return
            if (node.viewId == LauncherTreeParser.WIDGET_CONTAINER_ID) return
            if (node.viewId == LauncherTreeParser.HOTSEAT_ID) return
            if (node.className?.endsWith("SeekBar") == true) return

            val cls = node.className.orEmpty()
            // Skip folder containers here — handled explicitly so mini-icons don't duplicate as home icons.
            if (node.isClickable &&
                cls.endsWith("RelativeLayout") &&
                node.viewId != LauncherTreeParser.CLEAR_BODY_ID &&
                (
                    LauncherTreeParser.findFirstById(node, LauncherTreeParser.PREVIEW_CONTAINER_ID) != null ||
                        hasMiniIconChild(node)
                    )
            ) {
                return
            }

            if (node.viewId == LauncherTreeParser.CLEAR_BODY_ID && !node.bounds.isEmpty) {
                val label = node.contentDescription ?: return
                pending.add(label to node.bounds)
                return
            }

            if (node.isClickable && cls.endsWith("TextView") && !node.bounds.isEmpty) {
                val label = node.cleanIconLabel ?: return
                pending.add(label to node.bounds)
                return
            }

            node.children.forEach(::visit)
        }

        visit(workspace)
        val result = mutableListOf<RawScannedEntry>()
        for ((label, bounds) in pending) {
            val norm = LabelNormalizer.normalize(label).lowercase()
            val badge = if (norm in dualLabels) driver.detectDualBadge(bounds, isMiniIcon = false) else null
            val cell = GridMath.boundsToCell(bounds, metrics)
            result.add(
                RawScannedEntry(
                    label = label,
                    area = LocationArea.HOME,
                    page = page,
                    row = cell.row,
                    column = cell.column,
                    detectedDualBadge = badge,
                ),
            )
        }
        return result
    }

    private fun hasMiniIconChild(node: LauncherNode): Boolean {
        return node.children.any { ch ->
            (ch.isClickable && ch.className?.endsWith("ImageView") == true && !ch.contentDescription.isNullOrBlank()) ||
                hasMiniIconChild(ch)
        }
    }

    private suspend fun collectOpenFolderIcons(
        folderRoot: LauncherNode,
        page: Int,
        folderName: String,
        scrollStep: Int,
        dualLabels: Set<String>,
    ): List<RawScannedEntry> {
        val grid = LauncherTreeParser.findFirstById(folderRoot, LauncherTreeParser.FOLDER_GRID_ID) ?: return emptyList()
        val gridBounds = grid.bounds
        val rawNodes = mutableListOf<LauncherNode>()
        LauncherTreeParser.walk(grid) { node ->
            if (!node.isVisibleToUser || node.bounds.isEmpty) return@walk
            if (node.isClickable && node.className?.endsWith("TextView") == true) {
                if (!node.cleanIconLabel.isNullOrBlank()) rawNodes.add(node)
            }
        }
        val result = mutableListOf<RawScannedEntry>()
        for (node in rawNodes) {
            val label = node.cleanIconLabel ?: continue
            val norm = LabelNormalizer.normalize(label).lowercase()
            val badge = if (norm in dualLabels) driver.detectDualBadge(node.bounds, isMiniIcon = false) else null
            val cell = GridMath.folderBoundsToCell(node.bounds, gridBounds, columns = 3)
            result.add(
                RawScannedEntry(
                    label = label,
                    area = LocationArea.HOME,
                    page = page,
                    row = cell.row,
                    column = cell.column,
                    folderName = folderName,
                    folderPage = scrollStep,
                    detectedDualBadge = badge,
                ),
            )
        }
        return result
    }

    private suspend fun goToFirstPage(initial: LauncherSnapshot?): LauncherSnapshot? {
        var snap = initial ?: driver.currentSnapshot() ?: return null
        var root = snap.root ?: return snap
        var indicator = LauncherTreeParser.parsePageIndicator(root)
        if (indicator != null && indicator.currentPage == 1) return snap

        // 1. Fast HyperOS shortcut: pressing Home a second time while already on the launcher
        //    jumps straight to default page 1 in ~0.1s with zero swiping!
        val prevHomeSig = LauncherTreeParser.visiblePageSignature(root)
        if (driver.pressHome()) {
            val jumped = driver.waitForTreeChange(prevHomeSig, timeoutMs = 700L)
            if (jumped?.root != null && LauncherTreeParser.parsePageIndicator(jumped.root)?.currentPage == 1) {
                return jumped
            }
            if (jumped?.root != null) {
                snap = jumped
                root = jumped.root
                indicator = LauncherTreeParser.parsePageIndicator(root)
            }
        }

        // 2. Try dot "1 screen" (both ACTION_CLICK and real tapBounds gesture).
        val dot1 = indicator?.clickableDots?.get(1)
        if (indicator != null && indicator.currentPage > 1 && dot1 != null) {
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            val acted = driver.clickNode(dot1) || driver.tapBounds(dot1.bounds)
            if (acted) {
                var jumped = driver.waitForTreeChange(prevSig, timeoutMs = 800L)
                if (jumped?.root != null && LauncherTreeParser.parsePageIndicator(jumped.root)?.currentPage == 1) {
                    return jumped
                }
                if (driver.tapBounds(dot1.bounds)) {
                    jumped = driver.waitForTreeChange(prevSig, timeoutMs = 800L)
                    if (jumped?.root != null && LauncherTreeParser.parsePageIndicator(jumped.root)?.currentPage == 1) {
                        return jumped
                    }
                }
            }
        }

        var safety = 0
        while (!driver.isCancelled && safety < 20) {
            val curRoot = snap.root ?: break
            val curInd = LauncherTreeParser.parsePageIndicator(curRoot)
            if (curInd != null && curInd.currentPage <= 1) break
            val prevSig = LauncherTreeParser.visiblePageSignature(curRoot)
            if (!driver.swipePreviousPage()) break
            val next = driver.waitForTreeChange(prevSig, timeoutMs = 850L) ?: break
            if (!next.isLauncher || next.isAppVault) {
                driver.swipeNextPage()
                return driver.waitForLauncher(timeoutMs = 800L)
            }
            val nextRoot = next.root ?: break
            if (LauncherTreeParser.visiblePageSignature(nextRoot) == prevSig) break
            snap = next
            safety++
        }
        return snap
    }

    private fun buildReview(
        timestamp: Long,
        pagesScanned: Int,
        foldersScanned: Int,
        rawEntries: List<RawScannedEntry>,
        cancelled: Boolean,
    ): ScanReviewResult {
        val appsByNormalizedLabel = installedApps.groupBy { LabelNormalizer.normalize(it.label).lowercase() }
        val appsByCompactKey = installedApps.groupBy { LabelNormalizer.compactKey(it.label) }
        val manualPackages = existingLocations
            .filter { it.source == LocationSource.MANUAL }
            .map { "${it.packageName}#${it.userSerial}" }
            .toSet()

        val found = mutableListOf<MatchedScanItem>()
        val unmatched = mutableListOf<RawScannedEntry>()
        val matchedAppKeys = mutableSetOf<String>()

        fun pickCandidate(candidates: List<InstalledAppEntity>, detectedDual: Boolean?): InstalledAppEntity? {
            if (candidates.isEmpty()) return null
            // If pixel badge detector identified Main vs Dual, match the EXACT instance!
            if (detectedDual != null) {
                val exactByDual = candidates.filter { it.isDualApp == detectedDual }
                if (exactByDual.isNotEmpty()) {
                    return exactByDual.firstOrNull { "${it.packageName}#${it.userSerial}" !in matchedAppKeys }
                        ?: exactByDual.first()
                }
            }
            // Otherwise prefer an unmatched candidate first (handles Dual Apps & same-named apps cleanly!).
            return candidates.firstOrNull { "${it.packageName}#${it.userSerial}" !in matchedAppKeys }
                ?: candidates.first()
        }

        for (raw in rawEntries) {
            val normKey = LabelNormalizer.normalize(raw.label).lowercase()
            val compactKey = LabelNormalizer.compactKey(raw.label)

            var app = pickCandidate(appsByNormalizedLabel[normKey].orEmpty(), raw.detectedDualBadge)
            if (app == null && compactKey.isNotEmpty()) {
                // Match ignoring spaces/hyphens/punctuation (e.g., "e-WeLink" <-> "eWeLink")
                app = pickCandidate(appsByCompactKey[compactKey].orEmpty(), raw.detectedDualBadge)
            }
            if (app == null && LabelNormalizer.isTruncated(raw.label)) {
                // Match truncated folder labels (e.g., "Services & fe..." -> "Services & feedback")
                val prefix = LabelNormalizer.stripEllipsis(raw.label).lowercase()
                if (prefix.length >= 4) {
                    val prefixMatches = installedApps.filter {
                        LabelNormalizer.normalize(it.label).lowercase().startsWith(prefix)
                    }
                    if (prefixMatches.size == 1) {
                        app = prefixMatches.first()
                    }
                }
            }

            if (app == null) {
                unmatched.add(raw)
                continue
            }
            val appKey = "${app.packageName}#${app.userSerial}"
            matchedAppKeys.add(appKey)
            val skippedManual = appKey in manualPackages
            val loc = AppLocationEntity(
                packageName = app.packageName,
                activity = app.activity,
                userSerial = app.userSerial,
                area = raw.area,
                page = raw.page,
                row = raw.row,
                column = raw.column,
                folderName = raw.folderName,
                folderPage = raw.folderPage,
                source = LocationSource.SCAN,
                updatedAt = timestamp,
                confirmed = true,
            )
            found.add(MatchedScanItem(raw = raw, app = app, location = loc, skippedDueToManual = skippedManual))
        }

        val missing = installedApps.filter { "${it.packageName}#${it.userSerial}" !in matchedAppKeys }

        return ScanReviewResult(
            scannedAtMillis = timestamp,
            pagesScanned = pagesScanned,
            foldersScanned = foldersScanned,
            found = found,
            unmatchedLabels = unmatched,
            missingApps = missing,
            cancelled = cancelled,
        )
    }

    companion object {
        private const val MAX_FOLDER_SCROLLS = 16
    }
}
