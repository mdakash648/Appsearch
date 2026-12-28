package com.akash.appkhoji.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.akash.appkhoji.domain.model.AppInfoConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appKhojiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "appkhoji_prefs",
)

data class AppPrefsState(
    val consentAccepted: Boolean = false,
    val restrictedSettingsConfirmed: Boolean = false,
    val backgroundPopupConfirmed: Boolean = false,
    val autostartBatteryLockConfirmed: Boolean = false,
    val diagnosticsOverlayEnabled: Boolean = false,
    val nextCaptureTag: String = "home",
    val gridRows: Int = AppInfoConstants.DEFAULT_GRID_ROWS,
    val gridColumns: Int = AppInfoConstants.DEFAULT_GRID_COLUMNS,
    val drawerEnabled: Boolean = false,
    val swipeSpeedMs: Long = 260L,
    val highlightDurationSeconds: Int = AppInfoConstants.DEFAULT_HIGHLIGHT_DURATION_SECONDS,
    val bubbleEnabled: Boolean = false,
    val bubbleOnRightEdge: Boolean = true,
    val bubbleYFraction: Float = 0.42f,
    val languageTag: String = "bn", // "bn" | "en" | "system"
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val CONSENT_ACCEPTED = booleanPreferencesKey("consent_accepted")
        val RESTRICTED_SETTINGS_CONFIRMED = booleanPreferencesKey("restricted_settings_confirmed")
        val BACKGROUND_POPUP_CONFIRMED = booleanPreferencesKey("background_popup_confirmed")
        val AUTOSTART_BATTERY_LOCK_CONFIRMED = booleanPreferencesKey("autostart_battery_lock_confirmed")
        val DIAGNOSTICS_OVERLAY_ENABLED = booleanPreferencesKey("diagnostics_overlay_enabled")
        val NEXT_CAPTURE_TAG = stringPreferencesKey("next_capture_tag")
        val GRID_ROWS = intPreferencesKey("grid_rows")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val DRAWER_ENABLED = booleanPreferencesKey("drawer_enabled")
        val SWIPE_SPEED_MS = longPreferencesKey("swipe_speed_ms")
        val HIGHLIGHT_DURATION_S = intPreferencesKey("highlight_duration_s")
        val BUBBLE_ENABLED = booleanPreferencesKey("bubble_enabled")
        val BUBBLE_RIGHT_EDGE = booleanPreferencesKey("bubble_right_edge")
        val BUBBLE_Y_FRACTION = floatPreferencesKey("bubble_y_fraction")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
    }

    val state: Flow<AppPrefsState> = context.appKhojiDataStore.data.map { prefs ->
        AppPrefsState(
            consentAccepted = prefs[Keys.CONSENT_ACCEPTED] ?: false,
            restrictedSettingsConfirmed = prefs[Keys.RESTRICTED_SETTINGS_CONFIRMED] ?: false,
            backgroundPopupConfirmed = prefs[Keys.BACKGROUND_POPUP_CONFIRMED] ?: false,
            autostartBatteryLockConfirmed = prefs[Keys.AUTOSTART_BATTERY_LOCK_CONFIRMED] ?: false,
            diagnosticsOverlayEnabled = prefs[Keys.DIAGNOSTICS_OVERLAY_ENABLED] ?: false,
            nextCaptureTag = prefs[Keys.NEXT_CAPTURE_TAG] ?: "home",
            gridRows = prefs[Keys.GRID_ROWS] ?: AppInfoConstants.DEFAULT_GRID_ROWS,
            gridColumns = prefs[Keys.GRID_COLUMNS] ?: AppInfoConstants.DEFAULT_GRID_COLUMNS,
            drawerEnabled = prefs[Keys.DRAWER_ENABLED] ?: false,
            swipeSpeedMs = prefs[Keys.SWIPE_SPEED_MS] ?: 260L,
            highlightDurationSeconds = prefs[Keys.HIGHLIGHT_DURATION_S] ?: AppInfoConstants.DEFAULT_HIGHLIGHT_DURATION_SECONDS,
            bubbleEnabled = prefs[Keys.BUBBLE_ENABLED] ?: false,
            bubbleOnRightEdge = prefs[Keys.BUBBLE_RIGHT_EDGE] ?: true,
            bubbleYFraction = prefs[Keys.BUBBLE_Y_FRACTION] ?: 0.42f,
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "bn",
        )
    }

    suspend fun setConsentAccepted(accepted: Boolean) {
        context.appKhojiDataStore.edit { it[Keys.CONSENT_ACCEPTED] = accepted }
    }

    suspend fun setRestrictedSettingsConfirmed(confirmed: Boolean) {
        context.appKhojiDataStore.edit { it[Keys.RESTRICTED_SETTINGS_CONFIRMED] = confirmed }
    }

    suspend fun setBackgroundPopupConfirmed(confirmed: Boolean) {
        context.appKhojiDataStore.edit { it[Keys.BACKGROUND_POPUP_CONFIRMED] = confirmed }
    }

    suspend fun setAutostartBatteryLockConfirmed(confirmed: Boolean) {
        context.appKhojiDataStore.edit { it[Keys.AUTOSTART_BATTERY_LOCK_CONFIRMED] = confirmed }
    }

    suspend fun setDiagnosticsOverlayEnabled(enabled: Boolean) {
        context.appKhojiDataStore.edit { it[Keys.DIAGNOSTICS_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setNextCaptureTag(tag: String) {
        val sanitized = tag.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "manual" }
        context.appKhojiDataStore.edit { it[Keys.NEXT_CAPTURE_TAG] = sanitized }
    }

    suspend fun setGridSettings(rows: Int, columns: Int, drawerEnabled: Boolean) {
        context.appKhojiDataStore.edit {
            it[Keys.GRID_ROWS] = rows.coerceIn(3, 10)
            it[Keys.GRID_COLUMNS] = columns.coerceIn(3, 6)
            it[Keys.DRAWER_ENABLED] = drawerEnabled
        }
    }

    suspend fun setSwipeSpeedMs(ms: Long) {
        context.appKhojiDataStore.edit { it[Keys.SWIPE_SPEED_MS] = ms.coerceIn(140L, 600L) }
    }

    suspend fun setHighlightDurationSeconds(seconds: Int) {
        context.appKhojiDataStore.edit { it[Keys.HIGHLIGHT_DURATION_S] = seconds.coerceIn(3, 30) }
    }

    suspend fun setBubbleEnabled(enabled: Boolean) {
        context.appKhojiDataStore.edit { it[Keys.BUBBLE_ENABLED] = enabled }
    }

    suspend fun setBubblePosition(onRightEdge: Boolean, yFraction: Float) {
        context.appKhojiDataStore.edit {
            it[Keys.BUBBLE_RIGHT_EDGE] = onRightEdge
            it[Keys.BUBBLE_Y_FRACTION] = yFraction.coerceIn(0.12f, 0.85f)
        }
    }

    suspend fun setLanguageTag(tag: String) {
        context.appKhojiDataStore.edit { it[Keys.LANGUAGE_TAG] = tag }
    }

    suspend fun clearAll() {
        context.appKhojiDataStore.edit { it.clear() }
    }
}
