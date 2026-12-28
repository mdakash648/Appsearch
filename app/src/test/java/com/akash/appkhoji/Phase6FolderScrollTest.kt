package com.akash.appkhoji

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.launcher.AutoScannerStateMachine
import com.akash.appkhoji.domain.launcher.FindOutcome
import com.akash.appkhoji.domain.launcher.FindRequest
import com.akash.appkhoji.domain.launcher.LauncherDriver
import com.akash.appkhoji.domain.launcher.LauncherNode
import com.akash.appkhoji.domain.launcher.LauncherSnapshot
import com.akash.appkhoji.domain.launcher.LauncherTreeParser
import com.akash.appkhoji.domain.launcher.NavigatorStateMachine
import com.akash.appkhoji.domain.launcher.ScreenRect
import com.akash.appkhoji.domain.model.AppInfoConstants
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase6FolderScrollTest {

    private val folderBounds = ScreenRect(324, 1810, 610, 2120)
    private val gridBounds = ScreenRect(168, 890, 1046, 2145)

    @Test
    fun autoScanScrollsThroughTallVerticalFolderWithoutDuplicates() = runTest {
        val viewports = listOf(
            listOf("Game1" to 900, "Game2" to 900, "Game3" to 900, "Game4" to 1220),
            listOf("Game4" to 900, "Game5" to 1220, "Game6" to 1540), // Game4 overlaps!
            listOf("Game6" to 900, "DeepGame" to 1220),
        )
        val apps = listOf(
            InstalledAppEntity("g1", "M", 0L, "Game1"),
            InstalledAppEntity("g2", "M", 0L, "Game2"),
            InstalledAppEntity("g3", "M", 0L, "Game3"),
            InstalledAppEntity("g4", "M", 0L, "Game4"),
            InstalledAppEntity("g5", "M", 0L, "Game5"),
            InstalledAppEntity("g6", "M", 0L, "Game6"),
            InstalledAppEntity("gd", "M", 0L, "DeepGame"),
        )
        val driver = ScrollingFolderDriver(
            totalPages = 1,
            folderPage = 1,
            verticalViewports = viewports,
        )

        val review = AutoScannerStateMachine(
            driver = driver,
            installedApps = apps,
            existingLocations = emptyList(),
            gridRows = 6,
            gridColumns = 4,
        ).scan()

        assertFalse(review.cancelled)
        assertEquals(1, review.foldersScanned)
        assertEquals(7, review.found.size) // zero duplicates!
        val deep = review.found.first { it.app.label == "DeepGame" }
        assertEquals("Games", deep.location.folderName)
        assertEquals(3, deep.location.folderPage)
        assertTrue(review.missingApps.isEmpty())
    }

    @Test
    fun navigatorJumpsDirectlyToSavedPageAndScrollsDeepInsideFolder() = runTest {
        val viewports = listOf(
            listOf("Game1" to 900, "Game2" to 900),
            listOf("Game3" to 900, "Game4" to 1220),
            listOf("DeepGame" to 1220),
        )
        val driver = ScrollingFolderDriver(
            totalPages = 4,
            folderPage = 3,
            verticalViewports = viewports,
        )
        val saved = AppLocationEntity(
            packageName = "gd",
            activity = "M",
            area = LocationArea.HOME,
            page = 3,
            row = 2,
            column = 1,
            folderName = "Games",
            folderPage = 3,
            source = LocationSource.SCAN,
            updatedAt = 1L,
            confirmed = true,
        )

        val outcome = NavigatorStateMachine(driver).find(
            FindRequest(
                packageName = "gd",
                activity = "M",
                userSerial = 0L,
                appLabel = "DeepGame",
                savedLocations = listOf(saved),
                gridRows = 6,
                gridColumns = 4,
                drawerEnabled = false,
            ),
        )

        assertTrue(outcome is FindOutcome.Found)
        val found = outcome as FindOutcome.Found
        assertEquals(3, found.location.page)
        assertEquals("Games", found.location.folderName)
        assertEquals(3, found.location.folderPage)
        // Must have jumped DIRECTLY to page 3 via dot click (no full sweep through pages 1, 2, 4!)
        assertEquals(listOf(3), driver.clickedDots)
        assertEquals(0, driver.nextPageSwipes)
    }

    @Test
    fun movedAppSweepsOnceThenDirectJumpsOnSecondSearch() = runTest {
        val driver = ScrollingFolderDriver(
            totalPages = 4,
            folderPage = 4,
            verticalViewports = listOf(listOf("MovedGame" to 900)),
            isFolderScrollable = false,
        )
        val staleSaved = AppLocationEntity(
            packageName = "mg",
            activity = "M",
            area = LocationArea.HOME,
            page = 1, // user moved it from page 1 to page 4 ("Games" folder)!
            row = 1,
            column = 1,
            folderName = null,
            source = LocationSource.SCAN,
            updatedAt = 1L,
            confirmed = true,
        )

        // 1st search: stale location misses -> sweeps ONCE -> finds new spot & flags locationUpdated = true
        val firstOutcome = NavigatorStateMachine(driver).find(
            FindRequest(
                packageName = "mg",
                activity = "M",
                userSerial = 0L,
                appLabel = "MovedGame",
                savedLocations = listOf(staleSaved),
                gridRows = 6,
                gridColumns = 4,
                drawerEnabled = false,
            ),
        )
        assertTrue(firstOutcome is FindOutcome.Found)
        val firstFound = firstOutcome as FindOutcome.Found
        assertEquals(4, firstFound.location.page)
        assertEquals("Games", firstFound.location.folderName)
        assertTrue(firstFound.locationUpdated)

        // 2nd search with the newly auto-saved location: jumps DIRECTLY to page 4 with ZERO page swipes!
        val driver2 = ScrollingFolderDriver(
            totalPages = 4,
            folderPage = 4,
            verticalViewports = listOf(listOf("MovedGame" to 900)),
            isFolderScrollable = false,
        )
        val secondOutcome = NavigatorStateMachine(driver2).find(
            FindRequest(
                packageName = "mg",
                activity = "M",
                userSerial = 0L,
                appLabel = "MovedGame",
                savedLocations = listOf(firstFound.location),
                gridRows = 6,
                gridColumns = 4,
                drawerEnabled = false,
            ),
        )
        assertTrue(secondOutcome is FindOutcome.Found)
        val secondFound = secondOutcome as FindOutcome.Found
        assertFalse(secondFound.locationUpdated)
        assertEquals(listOf(4), driver2.clickedDots)
        assertEquals(0, driver2.nextPageSwipes)
    }

    @Test
    fun autoScanFallsBackToHorizontalFolderPaging() = runTest {
        val horizontalPages = listOf(
            listOf("HGame1" to 900),
            listOf("HGame2" to 900),
        )
        val apps = listOf(
            InstalledAppEntity("h1", "M", 0L, "HGame1"),
            InstalledAppEntity("h2", "M", 0L, "HGame2"),
        )
        val driver = ScrollingFolderDriver(
            totalPages = 1,
            folderPage = 1,
            verticalViewports = listOf(horizontalPages[0]), // vertical scroll won't move
            horizontalPages = horizontalPages,
            hasHorizontalPager = true,
        )

        val review = AutoScannerStateMachine(
            driver = driver,
            installedApps = apps,
            existingLocations = emptyList(),
            gridRows = 6,
            gridColumns = 4,
        ).scan()

        assertEquals(2, review.found.size)
        assertTrue(review.found.any { it.app.label == "HGame2" && it.location.folderPage == 2 })
    }

    @Test
    fun smallSevenIconSystemAppFolderNeverTriggersScrollOrHorizontalSwipe() = runTest {
        val sevenApps = listOf("GetApps", "Downloads", "Services", "Lark Player", "Play Games", "Passwords", "Weather")
        val driver = ScrollingFolderDriver(
            totalPages = 1,
            folderPage = 1,
            verticalViewports = listOf(sevenApps.mapIndexed { i, n -> n to (900 + (i / 3) * 320) }),
            isFolderScrollable = false,
            hasHorizontalPager = false,
        )
        val apps = sevenApps.mapIndexed { i, n -> InstalledAppEntity("sys$i", "M", 0L, n) }

        val review = AutoScannerStateMachine(
            driver = driver,
            installedApps = apps,
            existingLocations = emptyList(),
            gridRows = 6,
            gridColumns = 4,
        ).scan()

        assertEquals(7, review.found.size)
        assertEquals(0, driver.folderScrollCalls)
        assertEquals(0, driver.folderHorizontalSwipes)
    }

    @Test
    fun navigatorJumpsToDot10ThenSwipesOnlyRemainingPagesForPage13() = runTest {
        val driver = ScrollingFolderDriver(
            totalPages = 14,
            folderPage = 13,
            maxVisibleDot = 10,
            verticalViewports = listOf(listOf("TargetGame" to 900)),
            isFolderScrollable = false,
        )
        val saved = AppLocationEntity(
            packageName = "tg",
            activity = "M",
            area = LocationArea.HOME,
            page = 13,
            row = 1,
            column = 1,
            folderName = "Games",
            folderPage = 1,
            source = LocationSource.SCAN,
            updatedAt = 1L,
            confirmed = true,
        )

        val outcome = NavigatorStateMachine(driver).find(
            FindRequest(
                packageName = "tg",
                activity = "M",
                userSerial = 0L,
                appLabel = "TargetGame",
                savedLocations = listOf(saved),
                gridRows = 6,
                gridColumns = 4,
                drawerEnabled = false,
            ),
        )

        assertTrue(outcome is FindOutcome.Found)
        assertEquals(listOf(10), driver.clickedDots)
        assertEquals(3, driver.nextPageSwipes) // 10 -> 11 -> 12 -> 13 (only 3 swipes instead of 12!)
    }

    private inner class ScrollingFolderDriver(
        private val totalPages: Int,
        private val folderPage: Int,
        private val verticalViewports: List<List<Pair<String, Int>>>,
        private val horizontalPages: List<List<Pair<String, Int>>>? = null,
        private val isFolderScrollable: Boolean = true,
        private val hasHorizontalPager: Boolean = false,
        private val maxVisibleDot: Int = totalPages,
    ) : LauncherDriver {
        override val screenWidth = 1220
        override val screenHeight = 2712
        override val isCancelled = false

        private var currentPage = 1
        private var folderOpen = false
        private var vIdx = 0
        private var hIdx = 0

        val clickedDots = mutableListOf<Int>()
        var nextPageSwipes = 0
        var folderScrollCalls = 0
        var folderHorizontalSwipes = 0

        override suspend fun pressHome(): Boolean {
            folderOpen = false
            return true
        }

        override suspend fun pressBack(): Boolean {
            if (folderOpen) {
                folderOpen = false
                vIdx = 0
                hIdx = 0
                return true
            }
            return false
        }

        override suspend fun waitForLauncher(timeoutMs: Long) = currentSnapshot()

        override suspend fun swipeNextPage(): Boolean {
            nextPageSwipes++
            return if (currentPage < totalPages) {
                currentPage++
                true
            } else {
                false
            }
        }

        override suspend fun swipePreviousPage(): Boolean {
            return if (currentPage > 1) {
                currentPage--
                true
            } else {
                false
            }
        }

        override suspend fun scrollFolderDown(folderGridBounds: ScreenRect?, scrollableNode: LauncherNode?): Boolean {
            folderScrollCalls++
            if (!folderOpen) return false
            if (horizontalPages != null) return true // simulate gesture accepted but no movement
            if (vIdx < verticalViewports.lastIndex) {
                vIdx++
                return true
            }
            return true // returns true at bottom so state machine checks unchanged signature
        }

        override suspend fun swipeFolderHorizontalNext(folderGridBounds: ScreenRect?): Boolean {
            folderHorizontalSwipes++
            if (!folderOpen) return false
            val hp = horizontalPages ?: return false
            if (hIdx < hp.lastIndex) {
                hIdx++
                return true
            }
            return false
        }

        override suspend fun tapBounds(bounds: ScreenRect): Boolean {
            if (currentPage == folderPage && bounds == folderBounds) {
                folderOpen = true
                vIdx = 0
                hIdx = 0
                return true
            }
            return false
        }

        override suspend fun clickNode(node: LauncherNode): Boolean {
            val target = node.contentDescription?.removeSuffix(" screen")?.toIntOrNull() ?: return false
            clickedDots.add(target)
            currentPage = target.coerceIn(1, totalPages)
            return true
        }

        override suspend fun waitForTreeChange(previousSignature: String, timeoutMs: Long) = currentSnapshot()

        override suspend fun currentSnapshot(): LauncherSnapshot {
            if (folderOpen) {
                val items = if (horizontalPages != null) horizontalPages[hIdx] else verticalViewports[vIdx]
                val root = LauncherNode(
                    id = 900,
                    packageName = AppInfoConstants.MIUI_HOME_PACKAGE,
                    isVisibleToUser = true,
                    children = listOf(
                        LauncherNode(
                            id = 901,
                            viewId = LauncherTreeParser.FOLDER_ID,
                            isVisibleToUser = true,
                            children = listOf(
                                LauncherNode(
                                    id = 902,
                                    viewId = LauncherTreeParser.FOLDER_TITLE_ID,
                                    text = "Games",
                                    isVisibleToUser = true,
                                ),
                                LauncherNode(
                                    id = 903,
                                    viewId = LauncherTreeParser.FOLDER_GRID_ID,
                                    bounds = gridBounds,
                                    isVisibleToUser = true,
                                    isScrollable = isFolderScrollable,
                                    children = items.mapIndexed { idx, (label, topY) ->
                                        val col = idx % 3
                                        val left = 168 + col * 296
                                        LauncherNode(
                                            id = 910 + idx,
                                            className = "android.widget.TextView",
                                            text = label,
                                            contentDescription = label,
                                            bounds = ScreenRect(left, topY, left + 286, topY + 286),
                                            isVisibleToUser = true,
                                            isClickable = true,
                                        )
                                    },
                                ),
                            ) + if (hasHorizontalPager) {
                                listOf(
                                    LauncherNode(
                                        id = 904,
                                        className = "android.widget.SeekBar",
                                        contentDescription = "Page ${hIdx + 1} of ${horizontalPages?.size ?: 1}",
                                        isVisibleToUser = true,
                                    ),
                                )
                            } else {
                                emptyList()
                            },
                        ),
                    ),
                )
                return LauncherSnapshot(AppInfoConstants.MIUI_HOME_PACKAGE, root)
            }

            val dots = (1..maxVisibleDot.coerceAtMost(totalPages)).map { p ->
                LauncherNode(
                    id = 500 + p,
                    className = "android.widget.ImageView",
                    contentDescription = "$p screen",
                    bounds = ScreenRect(300 + p * 45, 2180, 340 + p * 45, 2230),
                    isVisibleToUser = true,
                    isClickable = true,
                )
            }
            val seek = LauncherNode(
                id = 400,
                className = "android.widget.SeekBar",
                contentDescription = "Page $currentPage of $totalPages pages",
                isVisibleToUser = true,
                children = dots,
            )
            val wsChildren = buildList {
                if (currentPage == folderPage) {
                    add(
                        LauncherNode(
                            id = 101,
                            className = "android.widget.RelativeLayout",
                            contentDescription = "Games",
                            bounds = folderBounds,
                            isVisibleToUser = true,
                            isClickable = true,
                            children = listOf(
                                LauncherNode(id = 102, viewId = LauncherTreeParser.PREVIEW_CONTAINER_ID, isVisibleToUser = true),
                                LauncherNode(id = 103, viewId = LauncherTreeParser.ICON_TITLE_ID, text = "Games", bounds = folderBounds, isVisibleToUser = true),
                            ),
                        ),
                    )
                }
                add(seek)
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
    }
}
