package com.akash.appkhoji

import com.akash.appkhoji.domain.model.AppInfoConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppInfoConstantsTest {

    @Test
    fun supportedLaunchersIncludeMiuiAndPoco() {
        assertTrue(AppInfoConstants.isSupportedLauncher("com.miui.home"))
        assertTrue(AppInfoConstants.isSupportedLauncher("com.mi.android.globallauncher"))
        assertFalse(AppInfoConstants.isSupportedLauncher("com.android.launcher3"))
        assertFalse(AppInfoConstants.isSupportedLauncher(null))
    }

    @Test
    fun gridIndicesAreOneBased() {
        assertEquals(1, AppInfoConstants.MIN_GRID_INDEX)
        assertTrue(AppInfoConstants.DEFAULT_GRID_ROWS >= AppInfoConstants.MIN_GRID_INDEX)
        assertTrue(AppInfoConstants.DEFAULT_GRID_COLUMNS >= AppInfoConstants.MIN_GRID_INDEX)
    }
}
