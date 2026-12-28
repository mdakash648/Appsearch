package com.akash.appkhoji.ui.scan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.domain.launcher.ScanReviewResult
import com.akash.appkhoji.domain.model.AccessibilityHealth
import com.akash.appkhoji.ui.components.ServiceStatusBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanReviewScreen(
    health: AccessibilityHealth,
    isScanning: Boolean,
    reviewResult: ScanReviewResult?,
    onBack: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onApplyScan: (ScanReviewResult) -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.scan_title)) },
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
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!health.isFullyActive) {
                ServiceStatusBanner(health = health, onFixClick = onOpenOnboarding)
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.scan_card_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = stringResource(R.string.scan_card_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = if (isScanning) onCancelScan else onStartScan,
                            enabled = health.isFullyActive || isScanning,
                        ) {
                            Text(
                                if (isScanning) {
                                    stringResource(R.string.action_cancel)
                                } else {
                                    stringResource(R.string.scan_action_start)
                                },
                            )
                        }
                        if (reviewResult != null && reviewResult.found.any { !it.skippedDueToManual }) {
                            Button(onClick = { onApplyScan(reviewResult) }) {
                                Text(stringResource(R.string.scan_action_save))
                            }
                        }
                    }
                }
            }

            if (reviewResult != null) {
                Text(
                    text = stringResource(
                        R.string.scan_summary_line,
                        reviewResult.pagesScanned,
                        reviewResult.foldersScanned,
                        reviewResult.found.size,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text(stringResource(R.string.scan_tab_found, reviewResult.found.size)) },
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text(stringResource(R.string.scan_tab_unmatched, reviewResult.unmatchedLabels.size)) },
                    )
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = { Text(stringResource(R.string.scan_tab_missing, reviewResult.missingApps.size)) },
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (selectedTab) {
                        0 -> items(reviewResult.found) { item ->
                            val locText = when {
                                item.location.area == LocationArea.DOCK ->
                                    stringResource(R.string.home_location_saved_dock, item.location.column)
                                !item.location.folderName.isNullOrBlank() ->
                                    stringResource(R.string.home_location_saved_folder, item.location.page, item.location.folderName)
                                else ->
                                    stringResource(R.string.home_location_saved_home, item.location.page, item.location.row, item.location.column)
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(item.app.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (item.skippedDueToManual) {
                                            "$locText · ${stringResource(R.string.scan_kept_manual)}"
                                        } else {
                                            locText
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        1 -> items(reviewResult.unmatchedLabels) { raw ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(raw.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = stringResource(R.string.home_location_saved_home, raw.page, raw.row, raw.column),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        else -> items(reviewResult.missingApps) { app ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(app.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
