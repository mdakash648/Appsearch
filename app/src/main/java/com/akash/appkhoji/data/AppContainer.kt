package com.akash.appkhoji.data

import android.content.Context
import com.akash.appkhoji.data.apps.AppIconLoader
import com.akash.appkhoji.data.apps.InstalledAppsRepository
import com.akash.appkhoji.data.db.AppKhojiDatabase
import com.akash.appkhoji.data.diagnostics.DumpRepository
import com.akash.appkhoji.data.prefs.AppPreferences
import com.akash.appkhoji.data.repository.AppRepository
import com.akash.appkhoji.service.AccessibilityStatusMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Manual dependency container for AppKhoji.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val preferences = AppPreferences(appContext)
    val dumpRepository = DumpRepository(appContext)
    val accessibilityStatusMonitor = AccessibilityStatusMonitor(appContext)
    val database = AppKhojiDatabase.create(appContext)
    val iconLoader = AppIconLoader(appContext)

    val installedAppsRepository: InstalledAppsRepository = InstalledAppsRepository(
        context = appContext,
        iconLoader = iconLoader,
        onPackagesChanged = {
            appScope.launch { appRepository.syncInstalledApps() }
        },
    )

    val appRepository = AppRepository(
        database = database,
        installedAppsRepository = installedAppsRepository,
    )

    init {
        installedAppsRepository.startListening()
        appScope.launch {
            appRepository.syncInstalledApps()
        }
    }
}
