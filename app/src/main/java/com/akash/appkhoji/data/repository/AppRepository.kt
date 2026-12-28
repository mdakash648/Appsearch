package com.akash.appkhoji.data.repository

import com.akash.appkhoji.data.apps.InstalledAppsRepository
import com.akash.appkhoji.data.db.AppKhojiDatabase
import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.data.json.ImportMode
import com.akash.appkhoji.domain.launcher.ScanReviewResult
import com.akash.appkhoji.domain.search.AppSearchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/**
 * Coordinates installed app discovery, Room persistence, user aliases, and recency tracking.
 */
class AppRepository(
    private val database: AppKhojiDatabase,
    private val installedAppsRepository: InstalledAppsRepository,
) {
    private val appDao = database.appDao()
    private val locationDao = database.locationDao()

    val locations: Flow<List<AppLocationEntity>> = locationDao.observeAll()

    val searchItems: Flow<List<AppSearchItem>> = combine(
        appDao.observeAll(),
        locationDao.observeAll(),
    ) { apps, locations ->
        val byKey = locations.groupBy { "${it.packageName}#${it.userSerial}" }
        val byPackage = locations.groupBy { it.packageName }

        apps.map { app ->
            val matchedLocations = (byKey["${app.packageName}#${app.userSerial}"]
                ?: byPackage[app.packageName].orEmpty().filter { it.userSerial == app.userSerial })
                .sortedWith(
                    compareByDescending<AppLocationEntity> { it.source == LocationSource.MANUAL }
                        .thenByDescending { it.updatedAt },
                )
            AppSearchItem(
                packageName = app.packageName,
                activity = app.activity,
                userSerial = app.userSerial,
                label = app.label,
                aliases = app.aliases,
                lastUsedAt = app.lastUsedAt,
                isDualApp = app.isDualApp,
                locations = matchedLocations,
            )
        }
    }

    /**
     * Refreshes the installed apps table while preserving user-defined aliases and lastUsedAt timestamps.
     */
    suspend fun syncInstalledApps() = withContext(Dispatchers.IO) {
        val discovered = installedAppsRepository.queryLaunchableApps()
        val existing = appDao.getAll().associateBy { "${it.packageName}/${it.activity}#${it.userSerial}" }
        val discoveredKeys = HashSet<String>(discovered.size)

        val merged = discovered.map { fresh ->
            val key = "${fresh.packageName}/${fresh.activity}#${fresh.userSerial}"
            discoveredKeys.add(key)
            val prev = existing[key]
            if (prev != null) {
                fresh.copy(
                    aliases = prev.aliases,
                    lastUsedAt = prev.lastUsedAt,
                )
            } else {
                fresh
            }
        }

        if (merged.isNotEmpty()) {
            appDao.upsertAll(merged)
        }

        existing.forEach { (key, entity) ->
            if (key !in discoveredKeys) {
                appDao.deleteOne(entity.packageName, entity.activity, entity.userSerial)
            }
        }
    }

    suspend fun launchApp(item: AppSearchItem): Boolean {
        val ok = installedAppsRepository.launchApp(item.packageName, item.activity, item.userSerial)
        if (ok) {
            withContext(Dispatchers.IO) {
                appDao.updateLastUsed(
                    packageName = item.packageName,
                    activity = item.activity,
                    userSerial = item.userSerial,
                    timestamp = System.currentTimeMillis(),
                )
            }
        }
        return ok
    }

    suspend fun saveAliases(item: AppSearchItem, aliases: List<String>) = withContext(Dispatchers.IO) {
        val cleaned = aliases
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        appDao.updateAliases(
            packageName = item.packageName,
            activity = item.activity,
            userSerial = item.userSerial,
            aliases = cleaned,
        )
    }

    suspend fun getAllEntities(): List<InstalledAppEntity> = withContext(Dispatchers.IO) {
        appDao.getAll()
    }

    suspend fun getAllLocations(): List<AppLocationEntity> = withContext(Dispatchers.IO) {
        val current = mutableListOf<AppLocationEntity>()
        val apps = appDao.getAll()
        for (app in apps) {
            current.addAll(locationDao.getForApp(app.packageName, app.userSerial))
        }
        current
    }

    suspend fun saveManualLocation(location: AppLocationEntity) = withContext(Dispatchers.IO) {
        locationDao.upsertAll(listOf(location.copy(source = LocationSource.MANUAL, confirmed = true)))
    }

    suspend fun deleteLocation(id: Long) = withContext(Dispatchers.IO) {
        locationDao.deleteById(id)
    }

    suspend fun clearLocations() = withContext(Dispatchers.IO) {
        locationDao.clearAll()
    }

    suspend fun clearAllLocationsAndReset() = withContext(Dispatchers.IO) {
        locationDao.clearAll()
        val apps = appDao.getAll().map { it.copy(aliases = emptyList(), lastUsedAt = 0L) }
        if (apps.isNotEmpty()) appDao.upsertAll(apps)
    }

    suspend fun applyScanReview(result: ScanReviewResult) = withContext(Dispatchers.IO) {
        val toSave = result.found.filter { !it.skippedDueToManual }.map { it.location }
        locationDao.deleteNonManual()
        if (toSave.isNotEmpty()) {
            locationDao.upsertAll(toSave)
        }
    }

    suspend fun commitImport(locations: List<AppLocationEntity>, mode: ImportMode) = withContext(Dispatchers.IO) {
        if (mode == ImportMode.REPLACE) {
            locationDao.clearAll()
        }
        if (locations.isNotEmpty()) {
            locationDao.upsertAll(locations)
        }
    }
}
