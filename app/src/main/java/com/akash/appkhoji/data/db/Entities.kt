package com.akash.appkhoji.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class LocationArea {
    HOME,
    DOCK,
    DRAWER,
}

enum class LocationSource {
    SCAN,
    JSON,
    MANUAL,
}

@Entity(
    tableName = "installed_apps",
    primaryKeys = ["packageName", "activity", "userSerial"],
    indices = [
        Index(value = ["packageName"]),
        Index(value = ["label"]),
    ],
)
data class InstalledAppEntity(
    val packageName: String,
    val activity: String,
    val userSerial: Long = 0L,
    val label: String,
    val aliases: List<String> = emptyList(),
    val lastUsedAt: Long = 0L,
    val isDualApp: Boolean = false,
)

@Entity(
    tableName = "app_locations",
    indices = [
        Index(value = ["packageName"]),
        Index(value = ["area", "page", "row", "column"]),
    ],
)
data class AppLocationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val activity: String? = null,
    val userSerial: Long = 0L,
    val area: LocationArea,
    val page: Int,
    val row: Int,
    val column: Int,
    val folderName: String? = null,
    val folderPage: Int? = null,
    val source: LocationSource,
    val updatedAt: Long,
    val confirmed: Boolean = false,
)
