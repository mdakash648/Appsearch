package com.akash.appkhoji.domain.model

enum class OnboardingStepId {
    CONSENT,
    RESTRICTED_SETTINGS,
    ACCESSIBILITY,
    BACKGROUND_POPUP,
    AUTOSTART_BATTERY_LOCK,
}

enum class VerificationSource {
    SYSTEM_API,
    MIUI_BEST_EFFORT,
    USER_CONFIRMED,
}

data class AccessibilityHealth(
    val isEnabledInSettings: Boolean = false,
    val isServiceConnected: Boolean = false,
) {
    val isFullyActive: Boolean
        get() = isEnabledInSettings && isServiceConnected

    /** True when enabled in Settings but OS killed/unbound the service. */
    val isDisconnectedOrKilled: Boolean
        get() = isEnabledInSettings && !isServiceConnected
}
