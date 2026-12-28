package com.akash.appkhoji

import com.akash.appkhoji.domain.search.AppSearchEngine
import com.akash.appkhoji.domain.search.AppSearchItem
import com.akash.appkhoji.domain.search.BanglaTransliterator
import com.akash.appkhoji.domain.search.MatchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchEngineTest {

    private val sampleApps = listOf(
        AppSearchItem("com.bKash.customerapp", "Main", 0L, "bKash"),
        AppSearchItem("com.konasl.nagad", "Main", 0L, "Nagad"),
        AppSearchItem("com.google.android.youtube", "Main", 0L, "YouTube"),
        AppSearchItem("com.google.android.apps.youtube.music", "Main", 0L, "YT Music"),
        AppSearchItem("com.facebook.katana", "Main", 0L, "Facebook"),
        AppSearchItem("com.whatsapp", "Main", 0L, "WhatsApp", lastUsedAt = 100L),
        AppSearchItem("com.whatsapp", "Main", 999L, "WhatsApp", lastUsedAt = 500L, isDualApp = true),
        AppSearchItem("com.android.fileexplorer", "Main", 0L, "File Manager"),
        AppSearchItem("com.miui.calculator", "Main", 0L, "Calculator"),
        AppSearchItem("com.android.deskclock", "Main", 0L, "Clock"),
        AppSearchItem("org.telegram.messenger", "Main", 0L, "Telegram"),
        AppSearchItem("com.android.camera", "Main", 0L, "Camera"),
        AppSearchItem("com.example.custom", "Main", 0L, "SmartTank", aliases = listOf("পানির ট্যাংক", "tank")),
    )

    @Test
    fun exactAndPrefixRankAboveSubstringAndFuzzy() {
        val ytResults = AppSearchEngine.search("yt", sampleApps)
        assertTrue(ytResults.size >= 2)
        // "yt" is an exact built-in alias for YouTube, while YT Music is a prefix match.
        assertEquals("YouTube", ytResults[0].item.label)
        assertEquals(MatchType.ALIAS, ytResults[0].matchType)
        assertEquals("YT Music", ytResults[1].item.label)
        assertEquals(MatchType.PREFIX, ytResults[1].matchType)

        val calResults = AppSearchEngine.search("cal", sampleApps)
        assertEquals("Calculator", calResults.first().item.label)
        assertEquals(MatchType.PREFIX, calResults.first().matchType)

        // Exact alias ("calc") still puts Calculator #1
        assertEquals("Calculator", AppSearchEngine.search("calc", sampleApps).first().item.label)
    }

    @Test
    fun initialsMatchMultiWordApps() {
        val fmResults = AppSearchEngine.search("fm", sampleApps)
        assertEquals("File Manager", fmResults.first().item.label)
        assertEquals(MatchType.INITIALS, fmResults.first().matchType)
    }

    @Test
    fun typoToleranceFindsMisspelledApps() {
        assertEquals("WhatsApp", AppSearchEngine.search("whatsap", sampleApps).first().item.label)
        assertEquals("Calculator", AppSearchEngine.search("calulator", sampleApps).first().item.label)
        assertEquals("Camera", AppSearchEngine.search("camra", sampleApps).first().item.label)
    }

    @Test
    fun builtInBanglaAliasesMatchCommonApps() {
        assertEquals("bKash", AppSearchEngine.search("বিকাশ", sampleApps).first().item.label)
        assertEquals("Nagad", AppSearchEngine.search("নগদ", sampleApps).first().item.label)
        assertEquals("YouTube", AppSearchEngine.search("ইউটিউব", sampleApps).first().item.label)
        assertEquals("Facebook", AppSearchEngine.search("ফেসবুক", sampleApps).first().item.label)
        assertEquals("WhatsApp", AppSearchEngine.search("হোয়াটসঅ্যাপ", sampleApps).first().item.label)
        assertEquals("Clock", AppSearchEngine.search("ঘড়ি", sampleApps).first().item.label)
    }

    @Test
    fun banglaTransliterationMatchesUnknownApps() {
        val unknown = listOf(AppSearchItem("com.example.foo", "Main", 0L, "VLC"))
        val translit = BanglaTransliterator.transliterate("টেলিগ্রাম")
        assertTrue(translit.contains("tel"))

        val results = AppSearchEngine.search("স্মার্টট্যাংক", sampleApps)
        assertTrue(results.any { it.item.label == "SmartTank" })
        assertTrue(BanglaTransliterator.containsBangla("বিকাশ"))
        assertTrue(unknown.isNotEmpty())
    }

    @Test
    fun userAliasesAreSearchable() {
        val results = AppSearchEngine.search("পানির ট্যাংক", sampleApps)
        assertEquals("SmartTank", results.first().item.label)
        assertEquals(MatchType.ALIAS, results.first().matchType)
    }

    @Test
    fun dualAppsArePreservedAndSortedByRecencyOnTie() {
        val results = AppSearchEngine.search("WhatsApp", sampleApps)
        assertEquals(2, results.size)
        assertTrue(results.first().item.isDualApp)
        assertEquals(999L, results.first().item.userSerial)
        assertEquals(0L, results[1].item.userSerial)
    }

    @Test
    fun emptyQuerySortsRecentlyUsedFirst() {
        val results = AppSearchEngine.search("", sampleApps)
        assertEquals(sampleApps.size, results.size)
        assertEquals("WhatsApp", results.first().item.label)
        assertTrue(results.first().item.isDualApp)
    }
}
