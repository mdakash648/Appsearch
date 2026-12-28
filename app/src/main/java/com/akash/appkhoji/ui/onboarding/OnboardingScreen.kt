package com.akash.appkhoji.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.prefs.AppPrefsState
import com.akash.appkhoji.domain.model.AccessibilityHealth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    prefs: AppPrefsState,
    health: AccessibilityHealth,
    isIgnoringBatteryOptimization: Boolean,
    miuiPopupAllowedBestEffort: Boolean?,
    miuiAutostartAllowedBestEffort: Boolean?,
    onBack: () -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onRestrictedConfirmedChange: (Boolean) -> Unit,
    onBackgroundPopupConfirmedChange: (Boolean) -> Unit,
    onAutostartConfirmedChange: (Boolean) -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val context = LocalContext.current

    val restrictedDone = prefs.restrictedSettingsConfirmed || health.isEnabledInSettings
    val popupDone = (miuiPopupAllowedBestEffort == true) || prefs.backgroundPopupConfirmed
    val autostartDone = (miuiAutostartAllowedBestEffort == true && isIgnoringBatteryOptimization) ||
        prefs.autostartBatteryLockConfirmed

    val allDone = prefs.consentAccepted && restrictedDone && health.isFullyActive && popupDone && autostartDone

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.onboarding_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Step 1: Consent
            ChecklistCard(
                title = stringResource(R.string.step1_title),
                description = stringResource(R.string.step1_desc),
                isDone = prefs.consentAccepted,
                statusText = if (prefs.consentAccepted) {
                    stringResource(R.string.status_done)
                } else {
                    stringResource(R.string.status_pending)
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = prefs.consentAccepted,
                        onCheckedChange = onConsentChange,
                    )
                    Text(
                        text = stringResource(R.string.step1_accept),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // Step 2: Allow restricted settings
            ChecklistCard(
                title = stringResource(R.string.step2_title),
                description = stringResource(R.string.step2_desc),
                isDone = restrictedDone,
                statusText = if (restrictedDone) {
                    stringResource(R.string.status_done)
                } else {
                    stringResource(R.string.status_pending)
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(onClick = { XiaomiSettingsIntents.openAppInfo(context) }) {
                        Text(stringResource(R.string.step2_button))
                    }
                    if (!health.isEnabledInSettings) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = prefs.restrictedSettingsConfirmed,
                                onCheckedChange = onRestrictedConfirmedChange,
                            )
                            Text(
                                text = stringResource(R.string.action_confirm_done),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Step 3: Accessibility service
            ChecklistCard(
                title = stringResource(R.string.step3_title),
                description = stringResource(R.string.step3_desc),
                isDone = health.isFullyActive,
                isWarning = health.isDisconnectedOrKilled,
                statusText = when {
                    health.isFullyActive -> stringResource(R.string.status_done)
                    health.isDisconnectedOrKilled -> stringResource(R.string.status_needs_reconnect)
                    else -> stringResource(R.string.status_pending)
                },
            ) {
                Button(onClick = { XiaomiSettingsIntents.openAccessibilitySettings(context) }) {
                    Text(stringResource(R.string.step3_button))
                }
            }

            // Step 4: MIUI background pop-up windows
            ChecklistCard(
                title = stringResource(R.string.step4_title),
                description = stringResource(R.string.step4_desc),
                isDone = popupDone,
                statusText = when {
                    miuiPopupAllowedBestEffort == true -> stringResource(R.string.status_done)
                    prefs.backgroundPopupConfirmed -> stringResource(R.string.status_user_confirmed)
                    else -> stringResource(R.string.status_pending)
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(onClick = { XiaomiSettingsIntents.openBackgroundPopupPermissions(context) }) {
                        Text(stringResource(R.string.step4_button))
                    }
                    if (miuiPopupAllowedBestEffort != true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = prefs.backgroundPopupConfirmed,
                                onCheckedChange = onBackgroundPopupConfirmedChange,
                            )
                            Text(
                                text = stringResource(R.string.action_confirm_done),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Step 5: Autostart, Battery saver, Recents lock
            ChecklistCard(
                title = stringResource(R.string.step5_title),
                description = stringResource(R.string.step5_desc),
                isDone = autostartDone,
                statusText = if (autostartDone) {
                    stringResource(R.string.status_done)
                } else {
                    stringResource(R.string.status_pending)
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isIgnoringBatteryOptimization) {
                            stringResource(R.string.step5_battery_status_ok)
                        } else {
                            stringResource(R.string.step5_battery_status_missing)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isIgnoringBatteryOptimization) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Button(onClick = { XiaomiSettingsIntents.openAutostartSettings(context) }) {
                            Text(stringResource(R.string.step5_autostart_button))
                        }
                        OutlinedButton(onClick = { XiaomiSettingsIntents.openBatterySettings(context) }) {
                            Text(stringResource(R.string.step5_battery_button))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = prefs.autostartBatteryLockConfirmed,
                            onCheckedChange = onAutostartConfirmedChange,
                        )
                        Text(
                            text = stringResource(R.string.action_confirm_done),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            if (allDone || health.isFullyActive) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.onboarding_all_done_cta))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ChecklistCard(
    title: String,
    description: String,
    isDone: Boolean,
    statusText: String,
    isWarning: Boolean = false,
    actions: @Composable () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val icon = when {
                        isDone -> Icons.Rounded.CheckCircle
                        isWarning -> Icons.Rounded.WarningAmber
                        else -> Icons.Rounded.RadioButtonUnchecked
                    }
                    val tint = when {
                        isDone -> MaterialTheme.colorScheme.primary
                        isWarning -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = tint,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = when {
                        isDone -> MaterialTheme.colorScheme.primaryContainer
                        isWarning -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isDone -> MaterialTheme.colorScheme.onPrimaryContainer
                            isWarning -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            actions()
        }
    }
}
