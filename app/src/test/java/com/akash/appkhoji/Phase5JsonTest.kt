package com.akash.appkhoji

import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.json.ImportMatchQuality
import com.akash.appkhoji.data.json.JsonParseResult
import com.akash.appkhoji.data.json.LocationJsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5JsonTest {

    private val apps = listOf(
        InstalledAppEntity("com.whatsapp", "Main", 0L, "WhatsApp"),
        InstalledAppEntity("com.google.android.youtube", "Main", 0L, "YouTube"),
    )

    @Test
    fun stripsMarkdownCodeFencesAndValidates() {
        val raw = """
            Here is your JSON:
            ```json
            {"version":1,"grid":{"rows":6,"columns":4},"apps":[{"name":"WhatsApp","packageName":null,"area":"home","page":2,"row":3,"column":1,"folder":null,"folderPage":null}]}
            ```
        """.trimIndent()
        val res = LocationJsonCodec.parseAndValidate(raw)
        assertTrue(res is JsonParseResult.Success)
        val payload = (res as JsonParseResult.Success).payload
        assertEquals(1, payload.apps.size)
        val preview = LocationJsonCodec.buildPreview(payload, apps)
        assertEquals(ImportMatchQuality.LABEL_EXACT, preview.first().quality)
        assertTrue(preview.first().accepted)
    }

    @Test
    fun rejectsBadVersionAndOutOfRangePage() {
        val badVer = """{"version":2,"grid":{"rows":6,"columns":4},"apps":[]}"""
        assertTrue(LocationJsonCodec.parseAndValidate(badVer) is JsonParseResult.Error)

        val badPage = """{"version":1,"grid":{"rows":6,"columns":4},"apps":[{"name":"WhatsApp","area":"home","page":0,"row":1,"column":1}]}"""
        assertTrue(LocationJsonCodec.parseAndValidate(badPage) is JsonParseResult.Error)

        val badArea = """{"version":1,"grid":{"rows":6,"columns":4},"apps":[{"name":"WhatsApp","area":"vault","page":1,"row":1,"column":1}]}"""
        assertTrue(LocationJsonCodec.parseAndValidate(badArea) is JsonParseResult.Error)
    }

    @Test
    fun exportThenImportRoundTripsWithPackageNames() {
        val payload = LocationJsonCodec.parseAndValidate(
            """{"version":1,"grid":{"rows":6,"columns":4},"apps":[{"name":"YouTube","packageName":"com.google.android.youtube","area":"home","page":1,"row":6,"column":3}]}""",
        ) as JsonParseResult.Success
        val preview = LocationJsonCodec.buildPreview(payload.payload, apps)
        assertEquals(ImportMatchQuality.PACKAGE_EXACT, preview.first().quality)
        val loc = preview.first().parsedLocation!!
        val exported = LocationJsonCodec.export(6, 4, apps, listOf(loc))
        assertTrue(exported.contains("com.google.android.youtube"))
        val reimported = LocationJsonCodec.parseAndValidate(exported)
        assertTrue(reimported is JsonParseResult.Success)
    }

    @Test
    fun aiPromptIncludesInstalledLabels() {
        val prompt = LocationJsonCodec.buildAiPrompt(6, 4, listOf("WhatsApp", "YouTube"))
        assertTrue(prompt.contains("WhatsApp"))
        assertTrue(prompt.contains("YouTube"))
        assertTrue(prompt.contains("Do not guess apps that are not visible."))
    }
}
