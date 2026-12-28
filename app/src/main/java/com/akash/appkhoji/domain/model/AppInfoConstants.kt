package com.akash.appkhoji.domain.model

/**
 * Core identifiers and constants shared across AppKhoji.
 */
object AppInfoConstants {
    const val MIUI_HOME_PACKAGE = "com.miui.home"
    const val POCO_LAUNCHER_PACKAGE = "com.mi.android.globallauncher"
    const val MIUI_PERSONAL_ASSISTANT_PACKAGE = "com.miui.personalassistant"
    const val MIUI_GLOBAL_MINUS_SCREEN_PACKAGE = "com.mi.android.globalminusscreen"

    val SUPPORTED_LAUNCHER_PACKAGES: Set<String> = setOf(
        MIUI_HOME_PACKAGE,
        POCO_LAUNCHER_PACKAGE,
    )

    val APP_VAULT_PACKAGES: Set<String> = setOf(
        MIUI_PERSONAL_ASSISTANT_PACKAGE,
        MIUI_GLOBAL_MINUS_SCREEN_PACKAGE,
    )

    const val MIN_GRID_INDEX = 1
    const val DEFAULT_GRID_ROWS = 6
    const val DEFAULT_GRID_COLUMNS = 4
    const val DEFAULT_HIGHLIGHT_DURATION_SECONDS = 8

    fun isSupportedLauncher(packageName: String?): Boolean {
        return packageName != null && packageName in SUPPORTED_LAUNCHER_PACKAGES
    }

    fun isAppVaultPackage(packageName: String?): Boolean {
        return packageName != null && packageName in APP_VAULT_PACKAGES
    }
}
