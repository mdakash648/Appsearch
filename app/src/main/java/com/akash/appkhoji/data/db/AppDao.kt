package com.akash.appkhoji.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM installed_apps ORDER BY lastUsedAt DESC, label COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<InstalledAppEntity>>

    @Query("SELECT * FROM installed_apps")
    suspend fun getAll(): List<InstalledAppEntity>

    @Upsert
    suspend fun upsertAll(apps: List<InstalledAppEntity>)

    @Query(
        "DELETE FROM installed_apps WHERE packageName = :packageName AND activity = :activity AND userSerial = :userSerial",
    )
    suspend fun deleteOne(packageName: String, activity: String, userSerial: Long)

    @Query(
        "UPDATE installed_apps SET aliases = :aliases WHERE packageName = :packageName AND activity = :activity AND userSerial = :userSerial",
    )
    suspend fun updateAliases(
        packageName: String,
        activity: String,
        userSerial: Long,
        aliases: List<String>,
    )

    @Query(
        "UPDATE installed_apps SET lastUsedAt = :timestamp WHERE packageName = :packageName AND activity = :activity AND userSerial = :userSerial",
    )
    suspend fun updateLastUsed(
        packageName: String,
        activity: String,
        userSerial: Long,
        timestamp: Long,
    )
}

@Dao
interface LocationDao {
    @Query("SELECT * FROM app_locations ORDER BY area ASC, page ASC, row ASC, column ASC")
    fun observeAll(): Flow<List<AppLocationEntity>>

    @Query("SELECT * FROM app_locations WHERE packageName = :packageName AND userSerial = :userSerial")
    suspend fun getForApp(packageName: String, userSerial: Long): List<AppLocationEntity>

    @Upsert
    suspend fun upsertAll(locations: List<AppLocationEntity>)

    @Query("DELETE FROM app_locations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM app_locations WHERE source != 'MANUAL'")
    suspend fun deleteNonManual()

    @Query("DELETE FROM app_locations")
    suspend fun clearAll()
}
