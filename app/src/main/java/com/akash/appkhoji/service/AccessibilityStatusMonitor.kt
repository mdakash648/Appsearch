package com.akash.appkhoji.service

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import com.akash.appkhoji.domain.model.AccessibilityHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks whether AppKhoji's AccessibilityService is enabled in Settings and actively connected.
 * Also provides best-effort MIUI/HyperOS checks for onboarding.
 */
class AccessibilityStatusMonitor(private val context: Context) {

    private val _health = MutableStateFlow(AccessibilityHealth())
    val health: StateFlow<AccessibilityHealth> = _health.asStateFlow()

    fun refresh() {
        val enabled = isServiceEnabledInSettings(context)
        val connected = AppKhojiAccessibilityService.isConnected.value
        _health.value = AccessibilityHealth(
            isEnabledInSettings = enabled,
            isServiceConnected = connected,
        )
    }

    fun onServiceConnectionChanged(connected: Boolean) {
        _health.value = AccessibilityHealth(
            isEnabledInSettings = isServiceEnabledInSettings(context),
            isServiceConnected = connected,
        )
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Best-effort check for MIUI's hidden OP_AUTO_START (10008).
     * Returns null when the OS blocks reflection or does not support the op.
     */
    fun checkMiuiAutostartBestEffort(): Boolean? = checkMiuiOpBestEffort(OP_AUTO_START)

    /**
     * Best-effort check for MIUI's hidden OP_BACKGROUND_START_ACTIVITY (10021).
     * Returns null when unavailable.
     */
    fun checkMiuiBackgroundPopupBestEffort(): Boolean? = checkMiuiOpBestEffort(OP_BACKGROUND_START_ACTIVITY)

    private fun checkMiuiOpBestEffort(opCode: Int): Boolean? {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return null
            val method = appOps.javaClass.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
            )
            val result = method.invoke(appOps, opCode, Process.myUid(), context.packageName) as? Int
            when (result) {
                AppOpsManager.MODE_ALLOWED -> true
                AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> false
                else -> null
            }
        }.getOrNull()
    }

    companion object {
        private const val OP_AUTO_START = 10008
        private const val OP_BACKGROUND_START_ACTIVITY = 10021

        fun isServiceEnabledInSettings(context: Context): Boolean {
            val expected = ComponentName(context, AppKhojiAccessibilityService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false

            return enabledServices.split(':')
                .mapNotNull { ComponentName.unflattenFromString(it) }
                .any { it == expected }
        }
    }
}
