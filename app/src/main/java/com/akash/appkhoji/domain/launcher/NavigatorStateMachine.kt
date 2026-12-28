package com.akash.appkhoji.domain.launcher

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.model.AppInfoConstants

/**
 * Abstraction over AccessibilityService interactions so NavigatorStateMachine
 * is 100% unit-testable with fake launcher node trees.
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
    suspend fun tapBounds(bounds: ScreenRect): Boolean
    suspend fun clickNode(node: LauncherNode): Boolean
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
)

sealed interface FindProgress {
    data object GoingHome : FindProgress
    data class CheckingPage(val current: Int, val total: Int?) : FindProgress
    data class OpeningFolder(val folderName: String) : FindProgress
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
 * 2. If a saved location exists, jump straight to its page (and open folder if needed) and verify.
 * 3. Otherwise (or if moved), peek off-screen `workspace` children on HyperOS 3 for a 0-swipe jump.
 * 4. If still not found, sweep pages from 1..N (dock + page + large folder mini-icons + opening collapsed folders).
 * 5. If launcher exposes no usable nodes, fall back to saved grid cell labeled "approximate".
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

        // 1. Check immediately visible page & dock first (0 swipes!)
        checkVisibleAndReturn(request, root0)?.let { return it }

        // 2. Try saved locations (if any) before full scan
        val savedHome = request.savedLocations.firstOrNull { it.area != LocationArea.DRAWER }
        if (savedHome != null && savedHome.page >= 1) {
            val jumped = navigateToPage(savedHome.page)
            if (driver.isCancelled) return FindOutcome.Cancelled("user")
            val jumpedRoot = jumped?.root
            if (jumpedRoot != null) {
                checkVisibleAndReturn(request, jumpedRoot)?.let { return it }
                if (!savedHome.folderName.isNullOrBlank()) {
                    checkFolderByName(request, jumpedRoot, savedHome.folderName, savedHome.page)?.let { return it }
                }
            }
        }

        // 3. Fast HyperOS 3 optimization: peek all workspace pages in the tree for an instant jump!
        val latestSnap = driver.currentSnapshot() ?: snapshot
        val latestRoot = latestSnap.root ?: root0
        val peekPages = LauncherTreeParser.peekPagesContainingLabel(latestRoot, request.appLabel)
        for (page in peekPages) {
            if (driver.isCancelled) return FindOutcome.Cancelled("user")
            val jumped = navigateToPage(page) ?: continue
            val jRoot = jumped.root ?: continue
            checkVisibleAndReturn(request, jRoot)?.let { return it }
        }

        // 4. Full sweep: go to page 1, check each page + open every collapsed/large folder!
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

            // Check visible icons, dock & large folder mini-icons on this page
            checkVisibleAndReturn(request, curRoot)?.let { return it }

            // Check inside collapsed and large folders on this page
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

        // 5. Fallback to saved approximate grid cell if available
        fallbackApproximate(request)?.let { return it }

        return FindOutcome.NotFound(request.appLabel)
    }

    private fun checkVisibleAndReturn(
        request: FindRequest,
        root: LauncherNode,
    ): FindOutcome.Found? {
        val match = LauncherTreeParser.findVisibleMatch(root, request.appLabel) ?: return null
        val page = LauncherTreeParser.parsePageIndicator(root)?.currentPage ?: 1
        val area = if (match.isInDock) LocationArea.DOCK else LocationArea.HOME
        val metrics = if (area == LocationArea.DOCK) {
            GridMath.defaultDockMetrics(driver.screenWidth, driver.screenHeight, request.gridColumns)
        } else {
            GridMath.defaultHomeMetrics(driver.screenWidth, driver.screenHeight, request.gridRows, request.gridColumns)
        }
        val cell = GridMath.boundsToCell(match.bounds, metrics)
        val location = AppLocationEntity(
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
        val alreadySavedIdentically = request.savedLocations.any { saved ->
            saved.area == location.area &&
                saved.page == location.page &&
                saved.row == location.row &&
                saved.column == location.column &&
                saved.folderName == location.folderName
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
        val folder = LauncherTreeParser.listVisibleFolders(root, driver.screenWidth)
            .firstOrNull { LabelNormalizer.isSameLabel(it.name, folderName) }
            ?: return null
        return openFolderAndSearch(request, folder, page, root)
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

        val folderRoot = afterSnap.root ?: return null
        if (!LauncherTreeParser.isFolderOpen(folderRoot)) return null

        val match = LauncherTreeParser.findVisibleMatch(folderRoot, request.appLabel)
        if (match != null) {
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
                folderName = LauncherTreeParser.getOpenFolderName(folderRoot) ?: folder.name,
                folderPage = 1,
                source = LocationSource.SCAN,
                updatedAt = System.currentTimeMillis(),
                confirmed = true,
            )
            return FindOutcome.Found(
                location = location,
                highlightBounds = match.bounds,
                isApproximate = false,
                locationUpdated = true,
            )
        }

        // Not inside this folder — close it and resume cleanly.
        driver.pressBack()
        driver.waitForTreeChange(LauncherTreeParser.visiblePageSignature(folderRoot), timeoutMs = 900L)
        return null
    }

    private suspend fun navigateToPage(targetPage: Int): LauncherSnapshot? {
        var snap = driver.currentSnapshot() ?: return null
        var root = snap.root ?: return snap
        var indicator = LauncherTreeParser.parsePageIndicator(root) ?: return snap
        if (indicator.currentPage == targetPage) return snap

        // Fast jump via clickable page dot when available (`"1 screen"`..`"10 screen"`)
        val dot = indicator.clickableDots[targetPage]
        if (dot != null) {
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            if (driver.clickNode(dot) || driver.tapBounds(dot.bounds)) {
                val updated = driver.waitForTreeChange(prevSig, timeoutMs = 1_200L)
                if (updated != null && updated.root != null) {
                    val newInd = LauncherTreeParser.parsePageIndicator(updated.root)
                    if (newInd?.currentPage == targetPage) return updated
                    snap = updated
                    root = updated.root
                    indicator = newInd ?: indicator
                }
            }
        }

        // Step page by page with swipes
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
            snap = driver.waitForTreeChange(prevSig) ?: break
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

        // Instant dot click to page 1 if available!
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

        // Swipe left until page 1, App Vault, package change, or no change
        var safety = 0
        while (!driver.isCancelled && safety < 20) {
            if (indicator != null && indicator.currentPage <= 1) break
            val prevSig = LauncherTreeParser.visiblePageSignature(root)
            if (!driver.swipePreviousPage()) break
            val next = driver.waitForTreeChange(prevSig, timeoutMs = 1_100L) ?: break
            if (!next.isLauncher || next.isAppVault) {
                // Stepped off into App Vault or another package — step back right!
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
}
