package com.akash.appkhoji.domain.launcher

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.model.AppInfoConstants

/**
 * Abstraction over AccessibilityService interactions so NavigatorStateMachine
 * and AutoScannerStateMachine are 100% unit-testable with fake launcher node trees.
 */
interface LauncherDriver {
    val screenWidth: Int
    val screenHeight: Int
    val isCancelled: Boolean

    suspend fun pressHome(): Boolean
    suspend fun pressBack(): Boolean
    suspend fun waitForLauncher(timeoutMs: Long = 2_500L): LauncherSnapshot?
    suspend fun currentSnapshot(): LauncherSnapshot?
    suspend fun swipeNextPage(): Boolean
    suspend fun swipePreviousPage(): Boolean
    suspend fun scrollFolderDown(folderGridBounds: ScreenRect?, scrollableNode: LauncherNode? = null): Boolean = false
    suspend fun swipeFolderHorizontalNext(folderGridBounds: ScreenRect?): Boolean = false
    suspend fun tapBounds(bounds: ScreenRect): Boolean
    suspend fun clickNode(node: LauncherNode): Boolean
    suspend fun detectDualBadge(bounds: ScreenRect, isMiniIcon: Boolean = false): Boolean? = null
    suspend fun waitForTreeChange(previousSignature: String, timeoutMs: Long = 1_200L): LauncherSnapshot?
}

data class LauncherSnapshot(
    val packageName: String?,
    val root: LauncherNode?,
) {
    val isLauncher: Boolean get() = AppInfoConstants.isSupportedLauncher(packageName)
    val isAppVault: Boolean get() = AppInfoConstants.isAppVaultPackage(packageName)
}

data class FindRequest(
    val packageName: String,
    val activity: String,
    val userSerial: Long,
    val appLabel: String,
    val savedLocations: List<AppLocationEntity>,
    val gridRows: Int,
    val gridColumns: Int,
    val drawerEnabled: Boolean,
    val isDualApp: Boolean = false,
    val hasDualTwin: Boolean = false,
    val twinLocations: List<AppLocationEntity> = emptyList(),
)

sealed interface FindProgress {
    data object GoingHome : FindProgress
    data class CheckingPage(val current: Int, val total: Int?) : FindProgress
    data class OpeningFolder(val folderName: String) : FindProgress
    data class ScrollingFolder(val folderName: String, val step: Int) : FindProgress
}

sealed interface FindOutcome {
    data class Found(
        val location: AppLocationEntity,
        val highlightBounds: ScreenRect,
        val isApproximate: Boolean,
        val locationUpdated: Boolean,
        val wasInLargeFolder: Boolean = false,
    ) : FindOutcome

    data class NotFound(val appLabel: String) : FindOutcome
    data class Cancelled(val reason: String) : FindOutcome
    data object LauncherUnavailable : FindOutcome
}

/**
 * Event-driven state machine for "Where is it?" app location on Xiaomi launchers.
 *
 * Strategy:
 * 1. GLOBAL_ACTION_HOME -> wait for launcher window.
 * 2. If a SAVED location exists (from Auto Scan / JSON / MANUAL):
 *    - Jump DIRECTLY to that exact page (dot click or straight swipe).
 *    - If inside a folder, check Large Folder mini-icon first, else open that folder
 *      and scroll down step-by-step (with horizontal fallback) until found!
 *    - Do NOT waste time sweeping all 14 pages & every other folder when already mapped!
 *    - If not found at the saved spot, try a 0-swipe HyperOS 3 workspace peek in case it moved
 *      to another home page; otherwise return NotFound with "Open" and "Rescan".
 * 3. If NO saved location exists yet (or user taps Rescan):
 *    - Check visible page/dock -> HyperOS 3 workspace peek -> full page & folder sweep
 *      (scrolling inside every folder until the bottom is reached).
 */
class NavigatorStateMachine(
    private val driver: LauncherDriver,
    private val onProgress: (FindProgress) -> Unit = {},
) {
    suspend fun find(request: FindRequest): FindOutcome {
        if (driver.isCancelled) return FindOutcome.Cancelled("pre-cancelled")

        onProgress(FindProgress.GoingHome)
        driver.pressHome()
        var snapshot = driver.waitForLauncher() ?: return FindOutcome.LauncherUnavailable
        if (driver.isCancelled) return FindOutcome.Cancelled("user")
        if (!snapshot.isLauncher) return FindOutcome.LauncherUnavailable

        // Close any lingering open folder first.
        snapshot.root?.let { root ->
            if (LauncherTreeParser.isFolderOpen(root)) {
                driver.pressBack()
                snapshot = driver.waitForTreeChange(LauncherTreeParser.visiblePageSignature(root)) ?: snapshot
            }
        }

        val root0 = snapshot.root
        if (root0 == null) {
            return fallbackApproximate(request) ?: FindOutcome.NotFound(request.appLabel)
        }

        // Fast path: if app is already visible right here on the home screen/dock (0 swipes!)
        checkVisibleAndReturn(request, root0)?.let { return it }

        val savedHome = request.savedLocations.firstOrNull { it.area != LocationArea.DRAWER }

        // 1. DIRECT JUMP when already mapped in Room DB (instant when app hasn't moved!)
        if (savedHome != null && savedHome.page >= 1) {
            val jumped = navigateToPage(savedHome.page)
            if (driver.isCancelled) return FindOutcome.Cancelled("user")
            val jumpedRoot = jumped?.root
            if (jumpedRoot != null) {
                // Directly visible on the saved page / dock / large folder mini-icon
                checkVisibleAndReturn(request, jumpedRoot)?.let { return it }

                // Open the saved folder and scroll through all of its rows/pages
                if (!savedHome.folderName.isNullOrBlank()) {
                    checkFolderByName(request, jumpedRoot, savedHome.folderName, savedHome.page)?.let { return it }
                }
            }
            // If NOT found at saved spot (user moved the app!), fall through to workspace peek
            // and ONE-TIME sweep below — the new location is saved automatically so the NEXT search jumps directly!
        }

        // 2. Fast HyperOS 3 workspace peek (0 swipes to detect which home page holds the app!)
        val latestSnap = driver.currentSnapshot() ?: snapshot
        val latestRoot = latestSnap.root ?: root0
        val peekPages = LauncherTreeParser.peekPagesContainingLabel(latestRoot, request.appLabel)
        for (page in peekPages) {
            if (driver.isCancelled) return FindOutcome.Cancelled("user")
            val jumped = navigateToPage(page) ?: continue
            val jRoot = jumped.root ?: continue
            checkVisibleAndReturn(request, jRoot)?.let { return it }
        }

        // 3. Full sweep (only runs for unmapped or moved apps; result auto-replaces stale location in DB!)
        val firstPageSnap = goToFirstPage()
        if (driver.isCancelled) return FindOutcome.Cancelled("user")

        var currentSnap = firstPageSnap ?: driver.currentSnapshot()
        val visitedSignatures = mutableSetOf<String>()
        var pageNum = 1
        val maxPages = 24

        while (currentSnap != null && pageNum <= maxPages) {
            if (driver.isCancelled) return FindOutcome.Cancelled("user")
            if (!currentSnap.isLauncher || currentSnap.isAppVault) break

            val curRoot = currentSnap.root ?: break
            val indicator = LauncherTreeParser.parsePageIndicator(curRoot)
            val actualPage = indicator?.currentPage ?: pageNum
            val totalPages = indicator?.totalPages
            onProgress(FindProgress.CheckingPage(actualPage, totalPages))

            val sig = LauncherTreeParser.visiblePageSignature(curRoot)
            if (sig in visitedSignatures && pageNum > 1) break
            visitedSignatures.add(sig)

            checkVisibleAndReturn(request, curRoot)?.let { return it }

            val folders = LauncherTreeParser.listVisibleFolders(curRoot, driver.screenWidth)
            for (folder in folders) {
                if (driver.isCancelled) return FindOutcome.Cancelled("user")
                onProgress(FindProgress.OpeningFolder(folder.name))
                val opened = openFolderAndSearch(request, folder, actualPage, curRoot)
                if (opened != null) return opened
            }

            if (totalPages != null && actualPage >= totalPages) break

            val prevSig = LauncherTreeParser.visiblePageSignature(driver.currentSnapshot()?.root ?: curRoot)
            val swiped = driver.swipeNextPage()
            if (!swiped) break
            currentSnap = driver.waitForTreeChange(prevSig)
            pageNum++
        }

        fallbackApproximate(request)?.let { return it }
        return FindOutcome.NotFound(request.appLabel)
    }

    private suspend fun checkVisibleAndReturn(
        request: FindRequest,
        root: LauncherNode,
    ): FindOutcome.Found? {
        val matches = LauncherTreeParser.findAllVisibleMatches(root, request.appLabel)
        if (matches.isEmpty()) return null
        val page = LauncherTreeParser.parsePageIndicator(root)?.currentPage ?: 1
        val savedHome = request.savedLocations.firstOrNull { it.area != LocationArea.DRAWER }

        // Evaluate every matching candidate on this page (supports Dual Apps & same-named icons!).
        val needDualCheck = request.isDualApp || request.hasDualTwin || matches.size > 1
        var bestFallback: Pair<FoundNodeMatch, AppLocationEntity>? = null

        for (match in matches) {
            val area = if (match.isInDock) LocationArea.DOCK else LocationArea.HOME
            val metrics = if (area == LocationArea.DOCK) {
                GridMath.defaultDockMetrics(driver.screenWidth, driver.screenHeight, request.gridColumns)
            } else {
                GridMath.defaultHomeMetrics(driver.screenWidth, driver.screenHeight, request.gridRows, request.gridColumns)
            }
            val cell = GridMath.boundsToCell(match.bounds, metrics)
            val loc = AppLocationEntity(
                packageName = request.packageName,
                activity = request.activity,
                userSerial = request.userSerial,
                area = area,
                page = page,
                row = cell.row,
                column = cell.column,
                folderName = match.folderName,
                folderPage = if (match.isInFolder) 1 else null,
                source = LocationSource.SCAN,
                updatedAt = System.currentTimeMillis(),
                confirmed = true,
            )

            // Skip a cell that is explicitly known to belong to the twin (Main vs Dual)!
            val belongsToTwin = request.twinLocations.any { twin ->
                twin.area == loc.area &&
                    twin.page == loc.page &&
                    twin.row == loc.row &&
                    twin.column == loc.column &&
                    twin.folderName == loc.folderName
            }
            if (belongsToTwin) continue

            // If we have a Dual twin, verify Xiaomi's yellow Dual App badge pixel signature locally!
            if (needDualCheck && (request.isDualApp || request.hasDualTwin)) {
                val badge = driver.detectDualBadge(match.bounds, isMiniIcon = match.isLargeFolderMiniIcon)
                if (badge != null) {
                    if (badge == request.isDualApp) {
                        return buildFoundOutcome(request, match, loc)
                    } else {
                        continue // Wrong twin (Main vs Dual) — keep looking!
                    }
                }
            }

            // If saved location matches this exact cell, return it immediately!
            if (savedHome != null &&
                savedHome.area == loc.area &&
                savedHome.page == loc.page &&
                savedHome.row == loc.row &&
                savedHome.column == loc.column &&
                savedHome.folderName == loc.folderName
            ) {
                return buildFoundOutcome(request, match, loc)
            }

            if (bestFallback == null) {
                bestFallback = match to loc
            }
        }

        val chosen = bestFallback ?: return null
        return buildFoundOutcome(request, chosen.first, chosen.second)
    }

    private fun buildFoundOutcome(
        request: FindRequest,
        match: FoundNodeMatch,
        location: AppLocationEntity,
    ): FindOutcome.Found {
        val alreadySavedIdentically = request.savedLocations.any { saved ->
            saved.area == location.area &&
                saved.page == location.page &&
                saved.row == location.row &&
                saved.column == location.column &&
                saved.folderName == location.folderName &&
                saved.folderPage == location.folderPage
        }
        return FindOutcome.Found(
            location = location,
            highlightBounds = match.bounds,
            isApproximate = false,
            locationUpdated = !alreadySavedIdentically,
            wasInLargeFolder = match.isLargeFolderMiniIcon,
        )
    }

    private suspend fun checkFolderByName(
        request: FindRequest,
        root: LauncherNode,
        folderName: String,
        page: Int,
    ): FindOutcome.Found? {
        val folders = LauncherTreeParser.listVisibleFolders(root, driver.screenWidth)
        val folder = folders.firstOrNull { LabelNormalizer.isSameLabel(it.name, folderName) }
            // Fallback: if multiple folders share a generic name like "Folder", check each on that saved page!
            ?: return null
        openFolderAndSearch(request, folder, page, root)?.let { return it }

        // If another folder on the SAME saved page shares the exact same name (common on Xiaomi: "Folder" ×2), check it too.
        val sameNameOthers = folders.filter {
            it !== folder && LabelNormalizer.isSameLabel(it.name, folderName)
        }
        for (other in sameNameOthers) {
            if (driver.isCancelled) return null
            val latestRoot = driver.currentSnapshot()?.root ?: root
            openFolderAndSearch(request, other, page, latestRoot)?.let { return it }
        }
        return null
    }

    private suspend fun openFolderAndSearch(
        request: FindRequest,
        folder: FolderCandidate,
        page: Int,
        homeRoot: LauncherNode,
    ): FindOutcome.Found? {
        val beforeSig = LauncherTreeParser.visiblePageSignature(homeRoot)
        // Always tap safe bounds (title strip on Large Folders) so we never launch an app!
        val tapped = driver.tapBounds(folder.tapBounds)
        if (!tapped) return null

        val afterSnap = driver.waitForTreeChange(beforeSig, timeoutMs = 1_100L) ?: return null
        if (driver.isCancelled) return null
        if (!afterSnap.isLauncher) {
            // Unexpected app launched — bounce right back home!
            driver.pressHome()
            driver.waitForLauncher()
            return null
        }

        var folderRoot = afterSnap.root ?: return null
        if (!LauncherTreeParser.isFolderOpen(folderRoot)) return null

        val actualFolderName = LauncherTreeParser.getOpenFolderName(folderRoot) ?: folder.name
        val visitedSigs = mutableSetOf<String>()
        var scrollStep = 1
        var useHorizontalMode = false

        while (!driver.isCancelled && scrollStep <= MAX_FOLDER_SCROLLS) {
            if (!LauncherTreeParser.isFolderOpen(folderRoot)) return null
            val sig = LauncherTreeParser.folderScrollSignature(folderRoot)
            if (sig in visitedSigs && scrollStep > 1) break
            visitedSigs.add(sig)

            val matches = LauncherTreeParser.findAllVisibleMatches(folderRoot, request.appLabel)
            val chosenMatch = selectMatchingFolderIcon(request, folderRoot, matches, page, actualFolderName)
            if (chosenMatch != null) {
                val gridBounds = LauncherTreeParser.getOpenFolderGridBounds(folderRoot)
                // If icon is clipped at the very bottom edge, scroll one more step so it's cleanly centered.
                if (!LauncherTreeParser.isIconComfortablyVisible(chosenMatch.bounds, gridBounds) &&
                    scrollStep < MAX_FOLDER_SCROLLS
                ) {
                    val nudged = if (useHorizontalMode) {
                        driver.swipeFolderHorizontalNext(gridBounds)
                    } else {
                        driver.scrollFolderDown(gridBounds, LauncherTreeParser.findScrollableNodeInFolder(folderRoot))
                    }
                    if (nudged) {
                        val nudgedSnap = driver.waitForTreeChange(sig, timeoutMs = 950L)
                        val nudgedRoot = nudgedSnap?.root
                        if (nudgedRoot != null && LauncherTreeParser.isFolderOpen(nudgedRoot)) {
                            val nudgedMatches = LauncherTreeParser.findAllVisibleMatches(nudgedRoot, request.appLabel)
                            val nudgedChosen = selectMatchingFolderIcon(request, nudgedRoot, nudgedMatches, page, actualFolderName)
                            if (nudgedChosen != null) {
                                return buildFolderFound(request, nudgedRoot, nudgedChosen, page, actualFolderName, scrollStep + 1)
                            }
                        }
                    }
                }
                return buildFolderFound(request, folderRoot, chosenMatch, page, actualFolderName, scrollStep)
            }

            onProgress(FindProgress.ScrollingFolder(actualFolderName, scrollStep))

            // NEVER inject scroll/swipe gestures into a small non-scrollable folder (prevents accidental icon launches!).
            if (!LauncherTreeParser.shouldAttemptFolderScroll(folderRoot)) break

            val gridBounds = LauncherTreeParser.getOpenFolderGridBounds(folderRoot)
            val scrollable = LauncherTreeParser.findScrollableNodeInFolder(folderRoot)
            val hasHorizontalPager = LauncherTreeParser.hasHorizontalFolderPager(folderRoot)
            val moved = if (useHorizontalMode && hasHorizontalPager) {
                driver.swipeFolderHorizontalNext(gridBounds)
            } else {
                driver.scrollFolderDown(gridBounds, scrollable)
            }
            if (!moved) break

            val nextSnap = driver.waitForTreeChange(sig, timeoutMs = 1_000L) ?: break
            if (!nextSnap.isLauncher) {
                driver.pressHome()
                driver.waitForLauncher()
                return null
            }
            val nextRoot = nextSnap.root ?: break
            if (!LauncherTreeParser.isFolderOpen(nextRoot)) return null

            val nextSig = LauncherTreeParser.folderScrollSignature(nextRoot)
            if (nextSig == sig) {
                // Only attempt horizontal folder paging when a real pager indicator exists!
                if (scrollStep == 1 && !useHorizontalMode && hasHorizontalPager) {
                    useHorizontalMode = true
                    if (!driver.swipeFolderHorizontalNext(gridBounds)) break
                    val hSnap = driver.waitForTreeChange(sig, timeoutMs = 900L) ?: break
                    val hRoot = hSnap.root ?: break
                    if (!LauncherTreeParser.isFolderOpen(hRoot)) return null
                    if (LauncherTreeParser.folderScrollSignature(hRoot) == sig) break
                    folderRoot = hRoot
                    scrollStep++
                    continue
                }
                break
            }

            folderRoot = nextRoot
            scrollStep++
        }

        // Not inside this folder — close it and resume cleanly.
        if (LauncherTreeParser.isFolderOpen(folderRoot)) {
            driver.pressBack()
            driver.waitForTreeChange(LauncherTreeParser.visiblePageSignature(folderRoot), timeoutMs = 900L)
        }
        return null
    }

    private suspend fun selectMatchingFolderIcon(
        request: FindRequest,
        folderRoot: LauncherNode,
        matches: List<FoundNodeMatch>,
        page: Int,
        folderName: String,
    ): FoundNodeMatch? {
        if (matches.isEmpty()) return null
        val gridBounds = LauncherTreeParser.getOpenFolderGridBounds(folderRoot)
        val savedHome = request.savedLocations.firstOrNull { it.area != LocationArea.DRAWER }
        var fallback: FoundNodeMatch? = null

        for (match in matches) {
            val cell = if (gridBounds != null) {
                GridMath.folderBoundsToCell(match.bounds, gridBounds, columns = 3)
            } else {
                GridMath.GridCell(1, 1)
            }
            val belongsToTwin = request.twinLocations.any { twin ->
                twin.area == LocationArea.HOME &&
                    twin.page == page &&
                    twin.folderName == folderName &&
                    twin.row == cell.row &&
                    twin.column == cell.column
            }
            if (belongsToTwin) continue

            if (request.isDualApp || request.hasDualTwin) {
                val badge = driver.detectDualBadge(match.bounds, isMiniIcon = false)
                if (badge != null) {
                    if (badge == request.isDualApp) return match else continue
                }
            }

            if (savedHome != null &&
                savedHome.page == page &&
                savedHome.folderName == folderName &&
                savedHome.row == cell.row &&
                savedHome.column == cell.column
            ) {
                return match
            }

            if (fallback == null) fallback = match
        }
        return fallback
    }

    private fun buildFolderFound(
        request: FindRequest,
        folderRoot: LauncherNode,
        match: FoundNodeMatch,
        page: Int,
        folderName: String,
        scrollStep: Int,
    ): FindOutcome.Found {
        val gridBounds = LauncherTreeParser.getOpenFolderGridBounds(folderRoot) ?: match.bounds
        val cell = GridMath.folderBoundsToCell(match.bounds, gridBounds, columns = 3)
        val location = AppLocationEntity(
            packageName = request.packageName,
            activity = request.activity,
            userSerial = request.userSerial,
            area = LocationArea.HOME,
            page = page,
            row = cell.row,
            column = cell.column,
            folderName = folderName,
            folderPage = scrollStep,
            source = LocationSource.SCAN,
            updatedAt = System.currentTimeMillis(),
            confirmed = true,
        )
        val alreadySavedIdentically = request.savedLocations.any { saved ->
            saved.area == location.area &&
                saved.page == location.page &&
                saved.row == location.row &&
                saved.column == location.column &&
                saved.folderName == location.folderName &&
                saved.folderPage == location.folderPage
        }
        return FindOutcome.Found(
            location = location,
            highlightBounds = match.bounds,
            isApproximate = false,
            locationUpdated = !alreadySavedIdentically,
        )
    }

    private suspend fun navigateToPage(targetPage: Int): LauncherSnapshot? {
        var snap = driver.currentSnapshot() ?: return null
        var root = snap.root ?: return snap
        var indicator = LauncherTreeParser.parsePageIndicator(root) ?: return snap
        if (indicator.currentPage == targetPage) return snap

        // Fast HyperOS shortcut for page 1: pressing Home while on the launcher jumps straight there.
        if (targetPage == 1) {
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            if (driver.pressHome()) {
                val updated = driver.waitForTreeChange(prevSig, timeoutMs = 700L)
                if (updated?.root != null) {
                    val newInd = LauncherTreeParser.parsePageIndicator(updated.root)
                    if (newInd?.currentPage == 1) return updated
                    snap = updated
                    root = updated.root
                    indicator = newInd ?: indicator
                }
            }
        }

        // Fast dot jump: exact dot if visible, OR nearest dot in the target direction (e.g. dot 10 for pages 11..14!)
        val jumpDotEntry = indicator.clickableDots[targetPage]?.let { targetPage to it }
            ?: if (targetPage > indicator.currentPage) {
                indicator.clickableDots.entries
                    .filter { it.key in (indicator.currentPage + 1)..targetPage }
                    .maxByOrNull { it.key }
                    ?.toPair()
            } else {
                indicator.clickableDots.entries
                    .filter { it.key in targetPage until indicator.currentPage }
                    .minByOrNull { it.key }
                    ?.toPair()
            }

        if (jumpDotEntry != null) {
            val (dotPage, dot) = jumpDotEntry
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            val clicked = driver.clickNode(dot) || driver.tapBounds(dot.bounds)
            if (clicked) {
                var updated = driver.waitForTreeChange(prevSig, timeoutMs = 800L)
                if (updated?.root != null) {
                    var newInd = LauncherTreeParser.parsePageIndicator(updated.root)
                    if (newInd?.currentPage == indicator.currentPage) {
                        if (driver.tapBounds(dot.bounds)) {
                            updated = driver.waitForTreeChange(prevSig, timeoutMs = 800L)
                            newInd = updated?.root?.let { LauncherTreeParser.parsePageIndicator(it) }
                        }
                    }
                    if (newInd?.currentPage == targetPage) return updated
                    if (updated?.root != null && newInd != null) {
                        snap = updated
                        root = updated.root
                        indicator = newInd
                    }
                    if (dotPage == targetPage && newInd?.currentPage == targetPage) return updated
                }
            }
        }

        var safety = 0
        while (indicator.currentPage != targetPage && safety < 20 && !driver.isCancelled) {
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            onProgress(FindProgress.CheckingPage(indicator.currentPage, indicator.totalPages))
            val moved = if (targetPage > indicator.currentPage) {
                driver.swipeNextPage()
            } else {
                driver.swipePreviousPage()
            }
            if (!moved) break
            snap = driver.waitForTreeChange(prevSig, timeoutMs = 850L) ?: break
            if (!snap.isLauncher || snap.isAppVault) break
            root = snap.root ?: break
            indicator = LauncherTreeParser.parsePageIndicator(root) ?: break
            safety++
        }
        return snap
    }

    private suspend fun goToFirstPage(): LauncherSnapshot? {
        var snap = driver.currentSnapshot() ?: return null
        var root = snap.root ?: return snap
        var indicator = LauncherTreeParser.parsePageIndicator(root)
        if (indicator != null && indicator.currentPage == 1) return snap

        // 1. Fast HyperOS shortcut: second Home press jumps straight to page 1.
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

        // 2. Try dot "1 screen" (ACTION_CLICK, then tapBounds fallback).
        val dot1 = indicator?.clickableDots?.get(1)
        if (indicator != null && indicator.currentPage > 1 && dot1 != null) {
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            if (driver.clickNode(dot1) || driver.tapBounds(dot1.bounds)) {
                val jumped = driver.waitForTreeChange(prevSig, timeoutMs = 1_200L)
                if (jumped != null && jumped.root != null) {
                    val newInd = LauncherTreeParser.parsePageIndicator(jumped.root)
                    if (newInd?.currentPage == 1) return jumped
                    snap = jumped
                    root = jumped.root
                    indicator = newInd
                }
            }
        }

        var safety = 0
        while (!driver.isCancelled && safety < 20) {
            if (indicator != null && indicator.currentPage <= 1) break
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            if (!driver.swipePreviousPage()) break
            val next = driver.waitForTreeChange(prevSig, timeoutMs = 1_100L) ?: break
            if (!next.isLauncher || next.isAppVault) {
                driver.swipeNextPage()
                return driver.waitForLauncher(timeoutMs = 1_000L)
            }
            val nextRoot = next.root ?: break
            val nextSig = LauncherTreeParser.visiblePageSignature(nextRoot)
            if (nextSig == prevSig) break
            snap = next
            root = nextRoot
            indicator = LauncherTreeParser.parsePageIndicator(nextRoot)
            safety++
        }
        return snap
    }

    private fun fallbackApproximate(request: FindRequest): FindOutcome.Found? {
        val saved = request.savedLocations.firstOrNull { it.area != LocationArea.DRAWER } ?: return null
        val rect = GridMath.cellToBounds(
            row = saved.row,
            column = saved.column,
            area = saved.area,
            screenWidth = driver.screenWidth,
            screenHeight = driver.screenHeight,
            rows = request.gridRows,
            columns = request.gridColumns,
        )
        return FindOutcome.Found(
            location = saved,
            highlightBounds = rect,
            isApproximate = true,
            locationUpdated = false,
        )
    }

    companion object {
        private const val MAX_FOLDER_SCROLLS = 16
    }
}
