package com.akash.appkhoji

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.launcher.AutoScannerStateMachine
import com.akash.appkhoji.domain.launcher.DualBadgeScorer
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

class Phase7DualAppTest {

    private val mainBounds = ScreenRect(38, 260, 324, 570)    // Row 1, Col 1
    private val dualBounds = ScreenRect(610, 260, 896, 570)   // Row 1, Col 3

    @Test
    fun dualBadgeScorerDetectsXiaomiYellowAmberBadge() {
        val amber = 0xFFFFB300.toInt()
        val blue = 0xFF2563EB.toInt()
        val white = 0xFFFFFFFF.toInt()

        val withBadge = IntArray(100) { i -> if (i < 16) amber else blue }
        val withoutBadge = IntArray(100) { i -> if (i < 50) blue else white }

        val dualRatio = DualBadgeScorer.yellowBadgeRatio(withBadge)
        val normalRatio = DualBadgeScorer.yellowBadgeRatio(withoutBadge)
        assertTrue(DualBadgeScorer.isDualBadgeScore(dualRatio, 0f))
        assertFalse(DualBadgeScorer.isDualBadgeScore(normalRatio, 0f))
    }

    @Test
    fun autoScanMatchesDualEvenWhenDualAppearsBeforeMain() = runTest {
        val apps = listOf(
            InstalledAppEntity("com.fb.orca", "Main", 0L, "Messenger", isDualApp = false),
            InstalledAppEntity("com.fb.orca", "Main", 999L, "Messenger", isDualApp = true),
        )
        // Put DUAL at Col 1 (first in tree!) and MAIN at Col 3 (second in tree!)
        val driver = DualAppDriver(
            badgeMap = mapOf(mainBounds to true, dualBounds to false),
        )

        val review = AutoScannerStateMachine(driver, apps, emptyList(), 6, 4).scan()
        assertEquals(2, review.found.size)

        val dualMapped = review.found.first { it.app.userSerial == 999L }
        val mainMapped = review.found.first { it.app.userSerial == 0L }
        assertEquals(1, dualMapped.location.column) // first icon had the Dual badge!
        assertEquals(3, mainMapped.location.column) // second icon was normal Main!
    }

    @Test
    fun navigatorDistinguishesDualFromMainByBadgeOnSamePage() = runTest {
        val driver = DualAppDriver(
            badgeMap = mapOf(mainBounds to false, dualBounds to true),
        )

        val dualOutcome = NavigatorStateMachine(driver).find(
            FindRequest(
                packageName = "com.fb.orca",
                activity = "Main",
                userSerial = 999L,
                appLabel = "Messenger",
                savedLocations = emptyList(),
                gridRows = 6,
                gridColumns = 4,
                drawerEnabled = false,
                isDualApp = true,
                hasDualTwin = true,
            ),
        )
        assertTrue(dualOutcome is FindOutcome.Found)
        assertEquals(3, (dualOutcome as FindOutcome.Found).location.column)

        val mainOutcome = NavigatorStateMachine(driver).find(
            FindRequest(
                packageName = "com.fb.orca",
                activity = "Main",
                userSerial = 0L,
                appLabel = "Messenger",
                savedLocations = emptyList(),
                gridRows = 6,
                gridColumns = 4,
                drawerEnabled = false,
                isDualApp = false,
                hasDualTwin = true,
            ),
        )
        assertTrue(mainOutcome is FindOutcome.Found)
        assertEquals(1, (mainOutcome as FindOutcome.Found).location.column)
    }

    @Test
    fun navigatorSkipsTwinLocationEvenWhenBadgeDetectorUnavailable() = runTest {
        val driver = DualAppDriver(badgeMap = emptyMap()) // simulates API < 30 / null screenshot
        val mainSaved = AppLocationEntity(
            packageName = "com.fb.orca",
            activity = "Main",
            userSerial = 0L,
            area = LocationArea.HOME,
            page = 1,
            row = 1,
            column = 1,
            source = LocationSource.SCAN,
            updatedAt = 1L,
            confirmed = true,
        )

        val dualOutcome = NavigatorStateMachine(driver).find(
            FindRequest(
                packageName = "com.fb.orca",
                activity = "Main",
                userSerial = 999L,
                appLabel = "Messenger",
                savedLocations = emptyList(),
                gridRows = 6,
                gridColumns = 4,
                drawerEnabled = false,
                isDualApp = true,
                hasDualTwin = true,
                twinLocations = listOf(mainSaved),
            ),
        )
        assertTrue(dualOutcome is FindOutcome.Found)
        assertEquals(3, (dualOutcome as FindOutcome.Found).location.column)
    }

    private inner class DualAppDriver(
        private val badgeMap: Map<ScreenRect, Boolean>,
    ) : LauncherDriver {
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
        override suspend fun detectDualBadge(bounds: ScreenRect, isMiniIcon: Boolean): Boolean? = badgeMap[bounds]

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
                                text = "Messenger", contentDescription = "Messenger",
                                bounds = mainBounds, isVisibleToUser = true, isClickable = true,
                            ),
                            LauncherNode(
                                id = 11, className = "android.widget.TextView",
                                text = "Messenger", contentDescription = "Messenger",
                                bounds = dualBounds, isVisibleToUser = true, isClickable = true,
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
}
