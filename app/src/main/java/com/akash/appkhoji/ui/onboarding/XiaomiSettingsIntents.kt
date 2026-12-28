package com.akash.appkhoji.ui.onboarding

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.akash.appkhoji.R

/**
 * Safely launches Android and Xiaomi HyperOS/MIUI settings screens with graceful fallbacks.
 */
object XiaomiSettingsIntents {

    fun openAppInfo(context: Context) {
        val intent = appInfoIntent(context)
        if (!tryStart(context, intent)) {
            tryStart(context, Intent(Settings.ACTION_SETTINGS))
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val primary = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        if (!tryStart(context, primary)) {
            fallbackToAppInfo(context)
        }
    }

    fun openBackgroundPopupPermissions(context: Context) {
        val candidates = listOf(
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity",
                )
                putExtra("extra_pkgname", context.packageName)
            },
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.AppPermissionsEditorActivity",
                )
                putExtra("extra_pkgname", context.packageName)
            },
            appInfoIntent(context),
        )
        launchWithFallback(context, candidates)
    }

    fun openAutostartSettings(context: Context) {
        val candidates = listOf(
            Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                )
            },
            Intent("miui.intent.action.OP_AUTO_START").apply {
                addCategory(Intent.CATEGORY_DEFAULT)
            },
            appInfoIntent(context),
        )
        launchWithFallback(context, candidates)
    }

    fun openBatterySettings(context: Context) {
        val candidates = listOf(
            Intent().apply {
                component = ComponentName(
                    "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
                )
                putExtra("package_name", context.packageName)
                putExtra("package_label", context.getString(R.string.app_name))
            },
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            appInfoIntent(context),
        )
        launchWithFallback(context, candidates)
    }

    private fun appInfoIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }

    private fun launchWithFallback(context: Context, intents: List<Intent>) {
        intents.forEachIndexed { index, intent ->
            if (tryStart(context, intent)) {
                if (index == intents.lastIndex && intents.size > 1) {
                    Toast.makeText(context, R.string.intent_fallback_toast, Toast.LENGTH_SHORT).show()
                }
                return
            }
        }
        Toast.makeText(context, R.string.intent_failed_toast, Toast.LENGTH_SHORT).show()
    }

    private fun fallbackToAppInfo(context: Context) {
        if (tryStart(context, appInfoIntent(context))) {
            Toast.makeText(context, R.string.intent_fallback_toast, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, R.string.intent_failed_toast, Toast.LENGTH_SHORT).show()
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
