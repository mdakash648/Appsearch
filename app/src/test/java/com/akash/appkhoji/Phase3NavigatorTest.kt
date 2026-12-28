package com.akash.appkhoji

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.launcher.FindOutcome
import com.akash.appkhoji.domain.launcher.FindRequest
import com.akash.appkhoji.domain.launcher.GridMath
import com.akash.appkhoji.domain.launcher.LabelNormalizer
import com.akash.appkhoji.domain.launcher.LauncherDriver
import com.akash.appkhoji.domain.launcher.LauncherNode
import com.akash.appkhoji.domain.launcher.LauncherSnapshot
import com.akash.appkhoji.domain.launcher.LauncherTreeParser
import com.akash.appkhoji.domain.launcher.ScreenRect
import com.akash.appkhoji.domain.model.AppInfoConstants
import com.akash.appkhoji.domain.launcher.NavigatorStateMachine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3NavigatorTest {

    @Test
    fun labelNormalizerStripsBadgesAndPercentages() {
        assertEquals("WhatsApp", LabelNormalizer.normalize("WhatsApp, 3 notifications"))
        assertEquals("Settings", LabelNormalizer.normalize("Settings: 1 new notification"))
        assertEquals("eWeLink", LabelNormalizer.normalize("eWeLink: 1 new notification"))
        assertEquals("Telegram", LabelNormalizer.normalize("Telegram: 5 unread messages"))
        assertEquals("imo", LabelNormalizer.normalize("imo 5"))
        assertEquals("Telegram", LabelNormalizer.normalize("Telegram (12+)"))
        assertEquals("", LabelNormalizer.normalize("39%"))
        assertTrue(LabelNormalizer.isSameLabel("YouTube", "youtube, 2 unread"))
        assertTrue(LabelNormalizer.isSameLabel("eWeLink", "eWeLink: 1 new notification"))
        assertEquals(90, LabelNormalizer.labelScore("Services & fe...", "Services & feedback"))
    }

    @Test
    fun gridMathMatchesVerifiedRedmiTurbo3Bounds() {
        val metrics = GridMath.defaultHomeMetrics(1220, 2712, rows = 6, columns = 4)
        // Page 1 dump: YouTube at [610,1810,896,2120] -> Row 6, Col 3
        val ytCell = GridMath.boundsToCell(ScreenRect(610, 1810, 896, 2120), metrics)
        assertEquals(6, ytCell.row)
        assertEquals(3, ytCell.column)

        // Page 2 dump: Clock at [38,260,324,570] -> Row 1, Col 1
        val clockCell = GridMath.boundsToCell(ScreenRect(38, 260, 324, 570), metrics)
        assertEquals(1, clockCell.row)
        assertEquals(1, clockCell.column)

        // Dock dump: Messages at [324,2305,610,2615] -> Col 2
        val dockMetrics = GridMath.defaultDockMetrics(1220, 2712, columns = 4)
        val msgCell = GridMath.boundsToCell(ScreenRect(324, 2305, 610, 2615), dockMetrics)
        assertEquals(1, msgCell.row)
        assertEquals(2, msgCell.column)

        // Folder dump: Tank at [760,1213,1046,1499] in 3-col grid starting at [168,890,1046,2145] -> Row 2, Col 3
        val folderCell = GridMath.folderBoundsToCell(
            bounds = ScreenRect(760, 1213, 1046, 1499),
            folderGridBounds = ScreenRect(168, 890, 1046, 2145),
            columns = 3,
        )
        assertEquals(2, folderCell.row)
        assertEquals(3, folderCell.column)
    }

    @Test
    fun parserReadsPageIndicatorLargeFolderAndCleaner() {
        val page1 = LauncherNode(
            id = 10,
            className = "android.widget.FrameLayout",
            isVisibleToUser = true,
            children = listOf(
                LauncherNode(
                    id = 11,
                    className = "android.widget.RelativeLayout",
                    viewId = LauncherTreeParser.CLEAR_BODY_ID,
                    contentDescription = "Cleaner",
                    bounds = ScreenRect(38, 1810, 324, 2120),
                    isVisibleToUser = true,
                    children = listOf(
                        LauncherNode(
                            id = 12,
                            className = "android.widget.TextView",
                            viewId = LauncherTreeParser.ICON_TITLE_ID,
                            text = "39%",
                            bounds = ScreenRect(38, 2043, 324, 2120),
                            isVisibleToUser = true,
                        ),
                    ),
                ),
                // 2x2 Large Folder
                LauncherNode(
                    id = 20,
                    className = "android.widget.RelativeLayout",
                    contentDescription = "Folder",
                    bounds = ScreenRect(610, 1500, 1182, 2120),
                    isVisibleToUser = true,
                    isClickable = true,
                    children = listOf(
                        LauncherNode(
                            id = 21,
                            className = "android.widget.ImageView",
                            contentDescription = "MyBL",
                            bounds = ScreenRect(828, 1559, 961, 1692),
                            isVisibleToUser = true,
                            isClickable = true,
                        ),
                        LauncherNode(
                            id = 22,
                            className = "android.widget.TextView",
                            viewId = LauncherTreeParser.ICON_TITLE_ID,
                            text = "Tools",
                            bounds = ScreenRect(610, 2043, 1182, 2120),
                            isVisibleToUser = true,
                        ),
                    ),
                ),
            ),
        )

        val page2Offscreen = LauncherNode(
            id = 30,
            className = "android.widget.FrameLayout",
            isVisibleToUser = false,
            children = listOf(
                LauncherNode(
                    id = 31,
                    className = "android.widget.TextView",
                    text = "CamScanner",
                    contentDescription = "CamScanner",
                    bounds = ScreenRect(2440, 260, 1220, 570),
                    isVisibleToUser = false,
                    isClickable = true,
                ),
            ),
        )

        val seekBar = LauncherNode(
            id = 5,
            className = "android.widget.SeekBar",
            contentDescription = "Page 1 of 14 pages",
            isVisibleToUser = true,
            children = listOf(
                LauncherNode(
                    id = 6,
                    className = "android.widget.ImageView",
                    contentDescription = "2 screen",
                    bounds = ScreenRect(398, 2186, 451, 2239),
                    isVisibleToUser = true,
                    isClickable = true,
                ),
            ),
        )

        val root = LauncherNode(
            id = 1,
            className = "android.widget.FrameLayout",
            packageName = AppInfoConstants.MIUI_HOME_PACKAGE,
            isVisibleToUser = true,
            children = listOf(
                LauncherNode(
                    id = 2,
                    viewId = LauncherTreeParser.WORKSPACE_ID,
                    isVisibleToUser = true,
                    children = listOf(page1, seekBar, page2Offscreen),
                ),
            ),
        )

        val indicator = LauncherTreeParser.parsePageIndicator(root)
        assertNotNull(indicator)
        assertEquals(1, indicator!!.currentPage)
        assertEquals(14, indicator.totalPages)
        assertTrue(indicator.clickableDots.containsKey(2))

        // Cleaner matches by contentDescription even though icon_title says "39%"
        val cleaner = LauncherTreeParser.findVisibleMatch(root, "Cleaner")
        assertNotNull(cleaner)
        assertEquals("Cleaner", cleaner!!.label)

        // Large Folder mini-icon matches directly on the home screen
        val myBl = LauncherTreeParser.findVisibleMatch(root, "MyBL")
        assertNotNull(myBl)
        assertTrue(myBl!!.isLargeFolderMiniIcon)
        assertEquals("Tools", myBl.folderName)

        // Large Folder tap bounds point safely to the title strip (not a mini-icon!)
        val folders = LauncherTreeParser.listVisibleFolders(root, screenWidth = 1220)
        assertEquals(1, folders.size)
        assertTrue(folders.first().isLargeFolder)
        assertEquals(ScreenRect(610, 2043, 1182, 2120), folders.first().tapBounds)

        // Off-screen peek finds CamScanner on page 2!
        assertEquals(listOf(2), LauncherTreeParser.peekPagesContainingLabel(root, "CamScanner"))
    }

    @Test
    fun navigatorJumpsDirectlyViaPeekAndDot() = runTest {
        val fake = FakeLauncherDriver(
            pages = listOf(
                makePage(1, listOf("YouTube" to ScreenRect(610, 1810, 896, 2120))),
                makePage(2, listOf("CamScanner" to ScreenRect(38, 260, 324, 570))),
            ),
        )
        val machine = NavigatorStateMachine(fake)
        val outcome = machine.find(makeRequest("CamScanner"))

        assertTrue(outcome is FindOutcome.Found)
        val found = outcome as FindOutcome.Found
        assertFalse(found.isApproximate)
        assertEquals(2, found.location.page)
        assertEquals(1, found.location.row)
        assertEquals(1, found.location.column)
        assertTrue(fake.clickedDotPage == 2)
    }

    @Test
    fun navigatorOpensCollapsedFolderAndFindsApp() = runTest {
        val folderBounds = ScreenRect(324, 1810, 610, 2120)
        val fake = FakeLauncherDriver(
            pages = listOf(
                LauncherNode(
                    id = 100,
                    isVisibleToUser = true,
                    children = listOf(
                        LauncherNode(
                            id = 101,
                            className = "android.widget.RelativeLayout",
                            contentDescription = "Tools",
                            bounds = folderBounds,
                            isVisibleToUser = true,
                            isClickable = true,
                            children = listOf(
                                LauncherNode(
                                    id = 102,
                                    viewId = LauncherTreeParser.PREVIEW_CONTAINER_ID,
                                    isVisibleToUser = true,
                                ),
                                LauncherNode(
                                    id = 103,
                                    viewId = LauncherTreeParser.ICON_TITLE_ID,
                                    text = "Tools",
                                    bounds = ScreenRect(324, 2043, 610, 2120),
                                    isVisibleToUser = true,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            folderContents = mapOf(
                folderBounds to listOf("NodeMcu" to ScreenRect(168, 890, 454, 1176)),
            ),
        )

        val outcome = NavigatorStateMachine(fake).find(makeRequest("NodeMcu"))
        assertTrue(outcome is FindOutcome.Found)
        val found = outcome as FindOutcome.Found
        assertEquals("Tools", found.location.folderName)
        assertEquals(1, found.location.row)
        assertEquals(1, found.location.column)
    }

    @Test
    fun navigatorFallsBackToApproximateWhenRootUnavailable() = runTest {
        val saved = AppLocationEntity(
            packageName = "com.example.x",
            activity = "Main",
            area = LocationArea.HOME,
            page = 3,
            row = 2,
            column = 4,
            source = LocationSource.MANUAL,
            updatedAt = 1L,
            confirmed = true,
        )
        val fake = FakeLauncherDriver(pages = emptyList(), nullRoot = true)
        val outcome = NavigatorStateMachine(fake).find(makeRequest("XApp", saved = listOf(saved)))
        assertTrue(outcome is FindOutcome.Found)
        assertTrue((outcome as FindOutcome.Found).isApproximate)
        assertEquals(3, outcome.location.page)
    }

    @Test
    fun navigatorSavesLocationOnZeroSwipeDirectHit() = runTest {
        val fake = FakeLauncherDriver(
            pages = listOf(
                makePage(1, listOf("YouTube" to ScreenRect(610, 1810, 896, 2120))),
            ),
        )
        val outcome = NavigatorStateMachine(fake).find(makeRequest("YouTube"))
        assertTrue(outcome is FindOutcome.Found)
        val found = outcome as FindOutcome.Found
        assertTrue(found.locationUpdated)
        assertEquals(1, found.location.page)
        assertEquals(6, found.location.row)
        assertEquals(3, found.location.column)
    }

    @Test
    fun navigatorRespectsCancellation() = runTest {
        val fake = FakeLauncherDriver(
            pages = listOf(makePage(1, listOf("YouTube" to ScreenRect(610, 1810, 896, 2120)))),
            cancelled = true,
        )
        val outcome = NavigatorStateMachine(fake).find(makeRequest("YouTube"))
        assertTrue(outcome is FindOutcome.Cancelled)
    }

    private fun makeRequest(label: String, saved: List<AppLocationEntity> = emptyList()) = FindRequest(
        packageName = "com.example.app",
        activity = "Main",
        userSerial = 0L,
        appLabel = label,
        savedLocations = saved,
        gridRows = 6,
        gridColumns = 4,
        drawerEnabled = false,
    )

    private fun makePage(num: Int, icons: List<Pair<String, ScreenRect>>): LauncherNode {
        return LauncherNode(
            id = 1000 + num,
            className = "android.widget.FrameLayout",
            children = icons.mapIndexed { idx, (label, rect) ->
                LauncherNode(
                    id = 2000 + num * 100 + idx,
                    className = "android.widget.TextView",
                    text = label,
                    contentDescription = label,
                    bounds = rect,
                    isClickable = true,
                )
            },
        )
    }

    private class FakeLauncherDriver(
        private val pages: List<LauncherNode>,
        private val folderContents: Map<ScreenRect, List<Pair<String, ScreenRect>>> = emptyMap(),
        private val nullRoot: Boolean = false,
        private val cancelled: Boolean = false,
    ) : LauncherDriver {
        override val screenWidth = 1220
        override val screenHeight = 2712
        override val isCancelled: Boolean get() = cancelled

        private var currentPage = 1
        private var openFolderApps: List<Pair<String, ScreenRect>>? = null
        var clickedDotPage: Int? = null

        override suspend fun pressHome(): Boolean {
            openFolderApps = null
            return true
        }

        override suspend fun pressBack(): Boolean {
            if (openFolderApps != null) {
                openFolderApps = null
                return true
            }
            return false
        }

        override suspend fun waitForLauncher(timeoutMs: Long): LauncherSnapshot = currentSnapshot()

        override suspend fun currentSnapshot(): LauncherSnapshot {
            if (nullRoot) return LauncherSnapshot(AppInfoConstants.MIUI_HOME_PACKAGE, null)
            val openApps = openFolderApps
            if (openApps != null) {
                val root = LauncherNode(
                    id = 9000,
                    packageName = AppInfoConstants.MIUI_HOME_PACKAGE,
                    isVisibleToUser = true,
                    children = listOf(
                        LauncherNode(
                            id = 9001,
                            viewId = LauncherTreeParser.FOLDER_ID,
                            isVisibleToUser = true,
                            children = listOf(
                                LauncherNode(
                                    id = 9002,
                                    viewId = LauncherTreeParser.FOLDER_TITLE_ID,
                                    text = "Tools",
                                    isVisibleToUser = true,
                                ),
                                LauncherNode(
                                    id = 9003,
                                    viewId = LauncherTreeParser.FOLDER_GRID_ID,
                                    bounds = ScreenRect(168, 890, 1046, 2145),
                                    isVisibleToUser = true,
                                    children = openApps.mapIndexed { i, (label, rect) ->
                                        LauncherNode(
                                            id = 9100 + i,
                                            className = "android.widget.TextView",
                                            text = label,
                                            contentDescription = label,
                                            bounds = rect,
                                            isVisibleToUser = true,
                                            isClickable = true,
                                        )
                                    },
                                ),
                            ),
                        ),
                    ),
                )
                return LauncherSnapshot(AppInfoConstants.MIUI_HOME_PACKAGE, root)
            }

            val total = pages.size.coerceAtLeast(1)
            val pageNodes = pages.mapIndexed { index, page ->
                val vis = (index + 1) == currentPage
                markVisibility(page, vis)
            }
            val dots = (1..total).map { p ->
                LauncherNode(
                    id = 500 + p,
                    className = "android.widget.ImageView",
                    contentDescription = "$p screen",
                    bounds = ScreenRect(300 + p * 50, 2180, 340 + p * 50, 2230),
                    isVisibleToUser = true,
                    isClickable = true,
                )
            }
            val seekBar = LauncherNode(
                id = 400,
                className = "android.widget.SeekBar",
                contentDescription = "Page $currentPage of $total pages",
                isVisibleToUser = true,
                children = dots,
            )
            val wsChildren = buildList {
                if (pageNodes.isNotEmpty()) add(pageNodes.first())
                add(seekBar)
                if (pageNodes.size > 1) addAll(pageNodes.drop(1))
            }
            val root = LauncherNode(
                id = 1,
                packageName = AppInfoConstants.MIUI_HOME_PACKAGE,
                isVisibleToUser = true,
                children = listOf(
                    LauncherNode(
                        id = 2,
                        viewId = LauncherTreeParser.WORKSPACE_ID,
                        isVisibleToUser = true,
                        children = wsChildren,
                    ),
                ),
            )
            return LauncherSnapshot(AppInfoConstants.MIUI_HOME_PACKAGE, root)
        }

        override suspend fun swipeNextPage(): Boolean {
            if (currentPage < pages.size) {
                currentPage++
                return true
            }
            return false
        }

        override suspend fun swipePreviousPage(): Boolean {
            if (currentPage > 1) {
                currentPage--
                return true
            }
            return false
        }

        override suspend fun tapBounds(bounds: ScreenRect): Boolean {
            val match = folderContents[bounds]
            if (match != null) {
                openFolderApps = match
                return true
            }
            return false
        }

        override suspend fun clickNode(node: LauncherNode): Boolean {
            val desc = node.contentDescription ?: return false
            val target = desc.removeSuffix(" screen").toIntOrNull() ?: return false
            clickedDotPage = target
            currentPage = target.coerceIn(1, pages.size.coerceAtLeast(1))
            return true
        }

        override suspend fun waitForTreeChange(previousSignature: String, timeoutMs: Long): LauncherSnapshot =
            currentSnapshot()

        private fun markVisibility(node: LauncherNode, visible: Boolean): LauncherNode {
            return node.copy(
                isVisibleToUser = visible,
                children = node.children.map { markVisibility(it, visible) },
            )
        }
    }
}
