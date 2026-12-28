package com.akash.appkhoji.data.db

import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AppKhojiConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>?): String {
        if (value.isNullOrEmpty()) return "[]"
        return json.encodeToString(value)
    }

    @TypeConverter
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(value) }.getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromArea(area: LocationArea): String = area.name

    @TypeConverter
    fun toArea(raw: String): LocationArea =
        runCatching { LocationArea.valueOf(raw) }.getOrDefault(LocationArea.HOME)

    @TypeConverter
    fun fromSource(source: LocationSource): String = source.name

    @TypeConverter
    fun toSource(raw: String): LocationSource =
        runCatching { LocationSource.valueOf(raw) }.getOrDefault(LocationSource.MANUAL)
}
