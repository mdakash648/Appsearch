package com.akash.appkhoji

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.launcher.AutoScannerStateMachine
import com.akash.appkhoji.domain.launcher.LauncherDriver
import com.akash.appkhoji.domain.launcher.LauncherNode
import com.akash.appkhoji.domain.launcher.LauncherSnapshot
import com.akash.appkhoji.domain.launcher.LauncherTreeParser
import com.akash.appkhoji.domain.launcher.ScreenRect
import com.akash.appkhoji.domain.model.AppInfoConstants
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4ScannerTest {

    @Test
    fun scannerFindsHomeDockAndRespectsManualEntries() = runTest {
        val apps = listOf(
            InstalledAppEntity("com.yt", "Main", 0L, "YouTube"),
            InstalledAppEntity("com.msg", "Main", 0L, "Messages"),
            InstalledAppEntity("com.cam", "Main", 0L, "Camera"),
            InstalledAppEntity("com.missing", "Main", 0L, "MissingApp"),
        )
        val existingManual = listOf(
            AppLocationEntity(
                packageName = "com.yt",
                activity = "Main",
                area = LocationArea.HOME,
                page = 5,
                row = 1,
                column = 1,
                source = LocationSource.MANUAL,
                updatedAt = 1L,
                confirmed = true,
            ),
        )
        val driver = SimpleScanDriver()
        val result = AutoScannerStateMachine(
            driver = driver,
            installedApps = apps,
            existingLocations = existingManual,
            gridRows = 6,
            gridColumns = 4,
        ).scan()

        assertFalse(result.cancelled)
        assertEquals(2, result.pagesScanned)
        assertTrue(result.found.any { it.app.label == "YouTube" && it.skippedDueToManual })
        assertTrue(result.found.any { it.app.label == "Messages" && it.location.area == LocationArea.DOCK })
        assertTrue(result.found.any { it.app.label == "Camera" && it.location.page == 2 })
        assertEquals(1, result.unmatchedLabels.size)
        assertEquals("UnknownShortcut", result.unmatchedLabels.first().label)
        assertEquals(1, result.missingApps.size)
        assertEquals("MissingApp", result.missingApps.first().label)
    }

    @Test
    fun scannerMatchesNotificationBadgedAndTruncatedIconsAndDualApps() = runTest {
        val apps = listOf(
            InstalledAppEntity("com.android.settings", "Main", 0L, "Settings"),
            InstalledAppEntity("com.coolkit", "Main", 0L, "eWeLink"),
            InstalledAppEntity("com.miui.bugreport", "Main", 0L, "Services & feedback"),
            InstalledAppEntity("com.whatsapp", "Main", 0L, "WhatsApp"),
            InstalledAppEntity("com.whatsapp", "Main", 999L, "WhatsApp", isDualApp = true),
        )
        val driver = object : LauncherDriver {
            override val screenWidth = 1220
            override val screenHeight = 2712
            override val isCancelled = false
            override suspend fun pressHome() = true
            override suspend fun pressBack() = false
            override suspend fun waitForLauncher(timeoutMs: Long) = currentSnapshot()
            override suspend fun swipeNextPage() = false
            override suspend fun swipePreviousPage() = false
            override suspend fun tapBounds(bounds: ScreenRect) = false
            override suspend fun clickNode(node: LauncherNode) = false
            override suspend fun waitForTreeChange(previousSignature: String, timeoutMs: Long) = currentSnapshot()
            override suspend fun currentSnapshot() = LauncherSnapshot(
                AppInfoConstants.MIUI_HOME_PACKAGE,
                LauncherNode(
                    id = 1,
                    packageName = AppInfoConstants.MIUI_HOME_PACKAGE,
                    isVisibleToUser = true,
                    children = listOf(
                        LauncherNode(
                            id = 2,
                            viewId = LauncherTreeParser.WORKSPACE_ID,
                            isVisibleToUser = true,
                            children = listOf(
                                LauncherNode(
                                    id = 10, className = "android.widget.TextView",
                                    text = "Settings", contentDescription = "Settings: 1 new notification",
                                    bounds = ScreenRect(38, 260, 324, 570), isVisibleToUser = true, isClickable = true,
                                ),
                                LauncherNode(
                                    id = 11, className = "android.widget.TextView",
                                    text = "eWeLink", contentDescription = "eWeLink: 1 new notification",
                                    bounds = ScreenRect(324, 260, 610, 570), isVisibleToUser = true, isClickable = true,
                                ),
                                LauncherNode(
                                    id = 12, className = "android.widget.TextView",
                                    text = "Services & fe...", contentDescription = "Services & fe...",
                                    bounds = ScreenRect(610, 260, 896, 570), isVisibleToUser = true, isClickable = true,
                                ),
                                LauncherNode(
                                    id = 13, className = "android.widget.TextView",
                                    text = "WhatsApp", contentDescription = "WhatsApp: 2 new messages",
                                    bounds = ScreenRect(38, 570, 324, 880), isVisibleToUser = true, isClickable = true,
                                ),
                                LauncherNode(
                                    id = 14, className = "android.widget.TextView",
                                    text = "WhatsApp", contentDescription = "WhatsApp",
                                    bounds = ScreenRect(324, 570, 610, 880), isVisibleToUser = true, isClickable = true,
                                ),
                                LauncherNode(
                                    id = 5, className = "android.widget.SeekBar",
                                    contentDescription = "Page 1 of 1 pages", isVisibleToUser = true,
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        val review = AutoScannerStateMachine(driver, apps, emptyList(), 6, 4).scan()
        assertEquals(5, review.found.size)
        assertTrue(review.unmatchedLabels.isEmpty())
        assertTrue(review.missingApps.isEmpty())
        assertTrue(review.found.any { it.app.userSerial == 999L })
    }

    private class SimpleScanDriver : LauncherDriver {
        override val screenWidth = 1220
        override val screenHeight = 2712
        override val isCancelled = false
        private var currentPage = 1

        override suspend fun pressHome() = true
        override suspend fun pressBack() = false
        override suspend fun waitForLauncher(timeoutMs: Long) = currentSnapshot()
        override suspend fun swipeNextPage(): Boolean {
            return if (currentPage < 2) {
                currentPage++
                true
            } else false
        }
        override suspend fun swipePreviousPage(): Boolean {
            return if (currentPage > 1) {
                currentPage--
                true
            } else false
        }
        override suspend fun tapBounds(bounds: ScreenRect) = false
        override suspend fun clickNode(node: LauncherNode): Boolean {
            val target = node.contentDescription?.removeSuffix(" screen")?.toIntOrNull() ?: return false
            currentPage = target
            return true
        }
        override suspend fun waitForTreeChange(previousSignature: String, timeoutMs: Long) = currentSnapshot()

        override suspend fun currentSnapshot(): LauncherSnapshot {
            val pageContent = if (currentPage == 1) {
                listOf(
                    LauncherNode(
                        id = 10, className = "android.widget.TextView", text = "YouTube",
                        contentDescription = "YouTube", bounds = ScreenRect(610, 1810, 896, 2120),
                        isVisibleToUser = true, isClickable = true,
                    ),
                    LauncherNode(
                        id = 11, className = "android.widget.TextView", text = "UnknownShortcut",
                        contentDescription = "UnknownShortcut", bounds = ScreenRect(38, 1810, 324, 2120),
                        isVisibleToUser = true, isClickable = true,
                    ),
                )
            } else {
                listOf(
                    LauncherNode(
                        id = 20, className = "android.widget.TextView", text = "Camera",
                        contentDescription = "Camera", bounds = ScreenRect(38, 260, 324, 570),
                        isVisibleToUser = true, isClickable = true,
                    ),
                )
            }
            val seek = LauncherNode(
                id = 5, className = "android.widget.SeekBar",
                contentDescription = "Page $currentPage of 2 pages",
                isVisibleToUser = true,
                children = listOf(
                    LauncherNode(
                        id = 6, className = "android.widget.ImageView", contentDescription = "1 screen",
                        bounds = ScreenRect(400, 2180, 450, 2230), isVisibleToUser = true, isClickable = true,
                    ),
                ),
            )
            val dock = LauncherNode(
                id = 30, viewId = LauncherTreeParser.HOTSEAT_ID, isVisibleToUser = true,
                children = listOf(
                    LauncherNode(
                        id = 31, className = "android.widget.TextView", text = "Messages",
                        contentDescription = "Messages", bounds = ScreenRect(324, 2305, 610, 2615),
                        isVisibleToUser = true, isClickable = true,
                    ),
                ),
            )
            val root = LauncherNode(
                id = 1, packageName = AppInfoConstants.MIUI_HOME_PACKAGE, isVisibleToUser = true,
                children = listOf(
                    LauncherNode(
                        id = 2, viewId = LauncherTreeParser.WORKSPACE_ID, isVisibleToUser = true,
                        children = pageContent + seek,
                    ),
                    dock,
                ),
            )
            return LauncherSnapshot(AppInfoConstants.MIUI_HOME_PACKAGE, root)
        }
    }
}
