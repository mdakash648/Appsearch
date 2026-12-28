package com.akash.appkhoji

import com.akash.appkhoji.data.diagnostics.BoundsDump
import com.akash.appkhoji.data.diagnostics.NodeDump
import com.akash.appkhoji.data.diagnostics.NodeTreeDump
import com.akash.appkhoji.data.diagnostics.WindowDump
import com.akash.appkhoji.domain.diagnostics.NodeTreeAnalyzer
import com.akash.appkhoji.domain.model.AccessibilityHealth
import com.akash.appkhoji.domain.model.AppInfoConstants
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1DiagnosticsTest {

    @Test
    fun appVaultPackagesAreRecognized() {
        assertTrue(AppInfoConstants.isAppVaultPackage("com.miui.personalassistant"))
        assertTrue(AppInfoConstants.isAppVaultPackage("com.mi.android.globalminusscreen"))
        assertFalse(AppInfoConstants.isAppVaultPackage("com.miui.home"))
        assertFalse(AppInfoConstants.isAppVaultPackage(null))
    }

    @Test
    fun accessibilityHealthDetectsKilledService() {
        val disabled = AccessibilityHealth(isEnabledInSettings = false, isServiceConnected = false)
        assertFalse(disabled.isFullyActive)
        assertFalse(disabled.isDisconnectedOrKilled)

        val killed = AccessibilityHealth(isEnabledInSettings = true, isServiceConnected = false)
        assertFalse(killed.isFullyActive)
        assertTrue(killed.isDisconnectedOrKilled)

        val healthy = AccessibilityHealth(isEnabledInSettings = true, isServiceConnected = true)
        assertTrue(healthy.isFullyActive)
        assertFalse(healthy.isDisconnectedOrKilled)
    }

    @Test
    fun analyzerSummarizesVisibleLabelsAndViewIds() {
        val bounds = BoundsDump(0, 0, 100, 100)
        val root = NodeDump(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.miui.home:id/workspace",
            boundsInScreen = bounds,
            isVisibleToUser = true,
            isScrollable = true,
            children = listOf(
                NodeDump(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.miui.home:id/icon_title",
                    text = "WhatsApp",
                    boundsInScreen = BoundsDump(10, 10, 90, 90),
                    isVisibleToUser = true,
                    isClickable = true,
                ),
                NodeDump(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.miui.home:id/icon_title",
                    contentDescription = "HiddenItem",
                    boundsInScreen = BoundsDump(10, 10, 90, 90),
                    isVisibleToUser = false,
                ),
            ),
        )
        val window = WindowDump(
            id = 1,
            type = "APPLICATION",
            isActive = true,
            boundsInScreen = bounds,
            packageName = "com.miui.home",
            root = root,
        )

        val summary = NodeTreeAnalyzer.summarize(listOf(window))
        assertEquals(1, summary.totalWindows)
        assertEquals(3, summary.totalNodes)
        assertEquals(2, summary.visibleNodes)
        assertEquals(1, summary.clickableNodes)
        assertEquals(1, summary.scrollableNodes)
        assertEquals(2, summary.nodesWithTextOrDesc)
        assertEquals(3, summary.nodesWithViewId)
        assertEquals(listOf("com.miui.home:id/workspace", "com.miui.home:id/icon_title"), summary.distinctViewIds)
        assertEquals(listOf("WhatsApp"), summary.sampleLabels)
    }

    @Test
    fun dumpSerializationRoundTrips() {
        val dump = NodeTreeDump(
            captureTag = "home",
            capturedAtMillis = 123456L,
            capturedAtIso = "2026-12-28T22:00:00.000+0600",
            deviceManufacturer = "Xiaomi",
            deviceModel = "24069RA21C",
            androidVersion = "16",
            sdkInt = 36,
            miOsVersion = "OS3.0",
            miuiVersion = "V816",
            screenWidthPx = 1220,
            screenHeightPx = 2712,
            densityDpi = 480,
            density = 3.0f,
            statusBarHeightPx = 110,
            navigationBarHeightPx = 48,
            activePackageName = "com.miui.home",
        )
        val json = Json { encodeDefaults = true }
        val encoded = json.encodeToString(dump)
        val decoded = json.decodeFromString<NodeTreeDump>(encoded)
        assertEquals(dump, decoded)
    }
}
