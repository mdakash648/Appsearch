package com.akash.appkhoji.data

import android.content.Context
import com.akash.appkhoji.data.diagnostics.DumpRepository
import com.akash.appkhoji.data.prefs.AppPreferences
import com.akash.appkhoji.service.AccessibilityStatusMonitor

/**
 * Manual dependency container for AppKhoji.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val preferences = AppPreferences(appContext)
    val dumpRepository = DumpRepository(appContext)
    val accessibilityStatusMonitor = AccessibilityStatusMonitor(appContext)
}
