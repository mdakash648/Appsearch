package com.akash.appkhoji.data.json

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.search.AppSearchEngine
import com.akash.appkhoji.domain.search.AppSearchItem
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object LocationJsonCodec {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val markdownFenceRegex = Regex("""^\s*```(?:json)?\s*\r?\n([\s\S]*?)\r?\n```\s*$""", RegexOption.IGNORE_CASE)

    fun stripMarkdownFences(raw: String): String {
        val trimmed = raw.trim()
        val match = markdownFenceRegex.matchEntire(trimmed)
        if (match != null) return match.groupValues[1].trim()
        // Fallback if AI added extra prose before/after the fenced block
        val firstFence = trimmed.indexOf("```")
        if (firstFence >= 0) {
            val secondFence = trimmed.indexOf("```", firstFence + 3)
            if (secondFence > firstFence) {
                val inner = trimmed.substring(firstFence + 3, secondFence)
                val firstNewline = inner.indexOf('\n')
                return if (firstNewline >= 0 && inner.substring(0, firstNewline).trim().equals("json", ignoreCase = true)) {
                    inner.substring(firstNewline + 1).trim()
                } else {
                    inner.trim()
                }
            }
        }
        return trimmed
    }

    fun parseAndValidate(rawText: String): JsonParseResult {
        val cleaned = stripMarkdownFences(rawText)
        if (cleaned.isEmpty()) {
            return JsonParseResult.Error("JSON is empty")
        }

        val payload = runCatching {
            json.decodeFromString<LocationExportJson>(cleaned)
        }.getOrElse { ex ->
            return JsonParseResult.Error("Invalid JSON syntax: ${ex.message?.take(120) ?: "parse error"}")
        }

        if (payload.version != 1) {
            return JsonParseResult.Error("Unsupported JSON version: ${payload.version} (expected 1)")
        }
        if (payload.grid.rows !in 1..20 || payload.grid.columns !in 1..12) {
            return JsonParseResult.Error("Invalid grid size: ${payload.grid.rows}x${payload.grid.columns}")
        }

        payload.apps.forEachIndexed { index, entry ->
            if (entry.name.isBlank()) {
                return JsonParseResult.Error("Entry #${index + 1} has an empty app name")
            }
            val area = entry.area.trim().lowercase()
            if (area !in setOf("home", "dock", "drawer")) {
                return JsonParseResult.Error("Entry #${index + 1} (${entry.name}) has invalid area '${entry.area}'")
            }
            if (entry.page < 1) {
                return JsonParseResult.Error("Entry #${index + 1} (${entry.name}) page must be >= 1")
            }
            if (entry.row < 1) {
                return JsonParseResult.Error("Entry #${index + 1} (${entry.name}) row must be >= 1")
            }
            if (entry.column < 1) {
                return JsonParseResult.Error("Entry #${index + 1} (${entry.name}) column must be >= 1")
            }
            if (entry.folderPage != null && entry.folderPage < 1) {
                return JsonParseResult.Error("Entry #${index + 1} (${entry.name}) folderPage must be >= 1")
            }
        }

        return JsonParseResult.Success(payload)
    }

    fun export(
        rows: Int,
        columns: Int,
        apps: List<InstalledAppEntity>,
        locations: List<AppLocationEntity>,
    ): String {
        val byPkg = apps.associateBy { "${it.packageName}#${it.userSerial}" }
        val entries = locations.map { loc ->
            val app = byPkg["${loc.packageName}#${loc.userSerial}"]
            LocationEntryJson(
                name = app?.label ?: loc.packageName,
                packageName = loc.packageName,
                area = loc.area.name.lowercase(),
                page = loc.page,
                row = loc.row,
                column = loc.column,
                folder = loc.folderName,
                folderPage = loc.folderPage,
            )
        }
        return json.encodeToString(
            LocationExportJson(
                version = 1,
                grid = GridJson(rows = rows, columns = columns),
                apps = entries,
            ),
        )
    }

    fun buildPreview(
        payload: LocationExportJson,
        installedApps: List<InstalledAppEntity>,
    ): List<ImportPreviewEntry> {
        val now = System.currentTimeMillis()
        val byPkg = installedApps.groupBy { it.packageName }
        val byLabelLower = installedApps.groupBy { it.label.trim().lowercase() }
        val searchItems = installedApps.map {
            AppSearchItem(it.packageName, it.activity, it.userSerial, it.label, it.aliases, it.lastUsedAt, it.isDualApp)
        }

        return payload.apps.map { entry ->
            val pkgMatch = entry.packageName?.takeIf { it.isNotBlank() }?.let { byPkg[it]?.firstOrNull() }
            val labelMatch = if (pkgMatch == null) byLabelLower[entry.name.trim().lowercase()]?.firstOrNull() else null
            val fuzzyMatch = if (pkgMatch == null && labelMatch == null) {
                val top = AppSearchEngine.search(entry.name, searchItems).firstOrNull()
                if (top != null && top.score >= 380) {
                    installedApps.firstOrNull {
                        it.packageName == top.item.packageName &&
                            it.activity == top.item.activity &&
                            it.userSerial == top.item.userSerial
                    }
                } else {
                    null
                }
            } else {
                null
            }

            val matched = pkgMatch ?: labelMatch ?: fuzzyMatch
            val quality = when {
                pkgMatch != null -> ImportMatchQuality.PACKAGE_EXACT
                labelMatch != null -> ImportMatchQuality.LABEL_EXACT
                fuzzyMatch != null -> ImportMatchQuality.FUZZY
                else -> ImportMatchQuality.UNMATCHED
            }
            val area = when (entry.area.trim().lowercase()) {
                "dock" -> LocationArea.DOCK
                "drawer" -> LocationArea.DRAWER
                else -> LocationArea.HOME
            }
            val loc = matched?.let { app ->
                AppLocationEntity(
                    packageName = app.packageName,
                    activity = app.activity,
                    userSerial = app.userSerial,
                    area = area,
                    page = entry.page,
                    row = entry.row,
                    column = entry.column,
                    folderName = entry.folder?.trim()?.takeIf { it.isNotEmpty() },
                    folderPage = entry.folderPage,
                    source = LocationSource.JSON,
                    updatedAt = now,
                    confirmed = quality != ImportMatchQuality.FUZZY,
                )
            }
            ImportPreviewEntry(
                raw = entry,
                matchedApp = matched,
                quality = quality,
                accepted = quality == ImportMatchQuality.PACKAGE_EXACT || quality == ImportMatchQuality.LABEL_EXACT,
                parsedLocation = loc,
            )
        }
    }

    fun buildAiPrompt(rows: Int, columns: Int, installedLabels: List<String>): String {
        val listText = installedLabels.sortedBy { it.lowercase() }.joinToString(", ")
        return """
These are screenshots of my Xiaomi home screen pages, dock, folders and app drawer, attached in order.
Return only valid JSON in this format:
{"version":1,"grid":{"rows":$rows,"columns":$columns},"apps":[{"name":"","area":"home|dock|drawer","page":1,"row":1,"column":1,"folder":null,"folderPage":null}]}
Rules: page, row and column start at 1. Count empty cells and widget space. For apps inside a folder, page/row/column are the folder's position and folderPage is the page inside it.
Use names exactly as in this installed app list: $listText
Do not guess apps that are not visible.
        """.trimIndent()
    }
}
