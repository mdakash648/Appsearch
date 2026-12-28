package com.akash.appkhoji.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.prefs.AppPrefsState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    versionName: String,
    prefs: AppPrefsState,
    onBack: () -> Unit,
    onBubbleToggle: (Boolean) -> Unit,
    onSwipeSpeedChange: (Long) -> Unit,
    onHighlightDurationChange: (Int) -> Unit,
    onGridChange: (rows: Int, cols: Int, drawer: Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onClearLocations: () -> Unit,
    onClearAllData: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    var showClearDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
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
            // Floating Bubble
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_bubble_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.settings_bubble_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = prefs.bubbleEnabled, onCheckedChange = onBubbleToggle)
                }
            }

            // Swipe Speed
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_swipe_speed), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            180L to R.string.settings_speed_fast,
                            260L to R.string.settings_speed_normal,
                            420L to R.string.settings_speed_slow,
                        ).forEach { (ms, labelRes) ->
                            FilterChip(
                                selected = prefs.swipeSpeedMs == ms,
                                onClick = { onSwipeSpeedChange(ms) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                }
            }

            // Highlight Duration
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_highlight_duration), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 8, 12, 15).forEach { sec ->
                            FilterChip(
                                selected = prefs.highlightDurationSeconds == sec,
                                onClick = { onHighlightDurationChange(sec) },
                                label = { Text(stringResource(R.string.settings_seconds, sec)) },
                            )
                        }
                    }
                }
            }

            // Grid Settings
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_grid_title), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5 to 4, 6 to 4, 6 to 5, 7 to 5).forEach { (r, c) ->
                            FilterChip(
                                selected = prefs.gridRows == r && prefs.gridColumns == c,
                                onClick = { onGridChange(r, c, prefs.drawerEnabled) },
                                label = { Text("${r}×$c") },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.settings_drawer_enabled), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = prefs.drawerEnabled,
                            onCheckedChange = { onGridChange(prefs.gridRows, prefs.gridColumns, it) },
                        )
                    }
                }
            }

            // Language
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "bn" to R.string.settings_lang_bn,
                            "en" to R.string.settings_lang_en,
                            "system" to R.string.settings_lang_system,
                        ).forEach { (tag, labelRes) ->
                            FilterChip(
                                selected = prefs.languageTag == tag,
                                onClick = { onLanguageChange(tag) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                }
            }

            // Tools & Data
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_tools_title), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenOnboarding) {
                            Text(stringResource(R.string.home_nav_onboarding))
                        }
                        OutlinedButton(onClick = onOpenDiagnostics) {
                            Text(stringResource(R.string.home_nav_diagnostics))
                        }
                    }
                    OutlinedButton(onClick = onClearLocations) {
                        Text(stringResource(R.string.settings_clear_locations))
                    }
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.settings_clear_all))
                    }
                }
            }

            Text(
                text = "${stringResource(R.string.app_name)} · ${stringResource(R.string.version_label, versionName)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.settings_clear_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { showClearDialog = false; onClearAllData() }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
