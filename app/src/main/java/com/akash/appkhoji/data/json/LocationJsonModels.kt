package com.akash.appkhoji.data.json

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import kotlinx.serialization.Serializable

@Serializable
data class LocationExportJson(
    val version: Int = 1,
    val grid: GridJson = GridJson(),
    val apps: List<LocationEntryJson> = emptyList(),
)

@Serializable
data class GridJson(
    val rows: Int = 6,
    val columns: Int = 4,
)

@Serializable
data class LocationEntryJson(
    val name: String,
    val packageName: String? = null,
    val area: String = "home",
    val page: Int = 1,
    val row: Int = 1,
    val column: Int = 1,
    val folder: String? = null,
    val folderPage: Int? = null,
)

enum class ImportMatchQuality {
    PACKAGE_EXACT,
    LABEL_EXACT,
    FUZZY,
    UNMATCHED,
}

data class ImportPreviewEntry(
    val raw: LocationEntryJson,
    val matchedApp: InstalledAppEntity?,
    val quality: ImportMatchQuality,
    val accepted: Boolean,
    val parsedLocation: AppLocationEntity?,
)

sealed interface JsonParseResult {
    data class Success(val payload: LocationExportJson) : JsonParseResult
    data class Error(val message: String) : JsonParseResult
}

enum class ImportMode {
    MERGE,
    REPLACE,
}
