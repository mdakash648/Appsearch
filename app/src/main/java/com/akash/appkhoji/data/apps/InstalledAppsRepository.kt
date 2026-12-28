package com.akash.appkhoji.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import com.akash.appkhoji.data.db.InstalledAppEntity

/**
 * Discovers installed launcher apps (including Dual Apps / secondary profiles) via LauncherApps
 * and listens for install, uninstall, and update events.
 */
class InstalledAppsRepository(
    context: Context,
    private val iconLoader: AppIconLoader,
    private val onPackagesChanged: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = appContext.getSystemService(Context.USER_SERVICE) as UserManager
    private val mainSerial = userManager.getSerialNumberForUser(Process.myUserHandle())
    private var callbackRegistered = false

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            iconLoader.evictPackage(packageName)
            onPackagesChanged()
        }

        override fun onPackageAdded(packageName: String, user: UserHandle) {
            onPackagesChanged()
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            iconLoader.evictPackage(packageName)
            onPackagesChanged()
        }

        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
            onPackagesChanged()
        }

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
            onPackagesChanged()
        }
    }

    fun startListening() {
        if (callbackRegistered) return
        val _ = runCatching {
            launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
            callbackRegistered = true
        }
    }

    fun stopListening() {
        if (!callbackRegistered) return
        val _ = runCatching { launcherApps.unregisterCallback(callback) }
        callbackRegistered = false
    }

    fun queryLaunchableApps(): List<InstalledAppEntity> {
        val result = mutableListOf<InstalledAppEntity>()
        val profiles = runCatching { userManager.userProfiles }.getOrDefault(listOf(Process.myUserHandle()))

        for (profile in profiles) {
            val serial = userManager.getSerialNumberForUser(profile)
            val isDual = serial != mainSerial
            val activities = runCatching {
                launcherApps.getActivityList(null, profile)
            }.getOrDefault(emptyList())

            for (info in activities) {
                val pkg = info.applicationInfo.packageName
                val cls = info.name
                if (pkg == appContext.packageName) continue
                val label = info.label?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
                result.add(
                    InstalledAppEntity(
                        packageName = pkg,
                        activity = cls,
                        userSerial = serial,
                        label = label,
                        isDualApp = isDual,
                    ),
                )
            }
        }
        return result
    }

    fun launchApp(packageName: String, activity: String, userSerial: Long): Boolean {
        val userHandle = userManager.getUserForSerialNumber(userSerial) ?: Process.myUserHandle()
        val component = ComponentName(packageName, activity)

        val launchedViaLauncherApps = runCatching {
            launcherApps.startMainActivity(component, userHandle, null, null)
            true
        }.getOrDefault(false)

        if (launchedViaLauncherApps) return true

        return runCatching {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                this.component = component
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
