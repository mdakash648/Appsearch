package com.akash.appkhoji.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.search.AppSearchItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationEditorScreen(
    apps: List<AppSearchItem>,
    initialAppKey: String?,
    gridRows: Int,
    gridColumns: Int,
    onBack: () -> Unit,
    onSave: (AppLocationEntity) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var selectedApp by remember(apps, initialAppKey) {
        mutableStateOf(apps.firstOrNull { it.uniqueKey == initialAppKey } ?: apps.firstOrNull())
    }
    var appFilter by remember { mutableStateOf("") }

    val existing = selectedApp?.locations?.firstOrNull()
    var area by remember(selectedApp?.uniqueKey) { mutableStateOf(existing?.area ?: LocationArea.HOME) }
    var page by remember(selectedApp?.uniqueKey) { mutableIntStateOf(existing?.page ?: 1) }
    var row by remember(selectedApp?.uniqueKey) { mutableIntStateOf(existing?.row ?: 1) }
    var column by remember(selectedApp?.uniqueKey) { mutableIntStateOf(existing?.column ?: 1) }
    var folderName by remember(selectedApp?.uniqueKey) { mutableStateOf(existing?.folderName.orEmpty()) }
    var folderPage by remember(selectedApp?.uniqueKey) { mutableIntStateOf(existing?.folderPage ?: 1) }

    val effectiveRows = if (area == LocationArea.DOCK) 1 else gridRows.coerceIn(1, 10)
    val effectiveCols = gridColumns.coerceIn(1, 6)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.editor_title)) },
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
            // App picker
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.editor_selected_app, selectedApp?.label ?: "-"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    OutlinedTextField(
                        value = appFilter,
                        onValueChange = { appFilter = it },
                        placeholder = { Text(stringResource(R.string.editor_filter_apps)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val filtered = remember(appFilter, apps) {
                        if (appFilter.isBlank()) apps.take(8)
                        else apps.filter { it.label.contains(appFilter, ignoreCase = true) }.take(8)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            filtered.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { app ->
                                        FilterChip(
                                            selected = selectedApp?.uniqueKey == app.uniqueKey,
                                            onClick = { selectedApp = app },
                                            label = { Text(app.label, maxLines = 1) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Area & page controls
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = area == LocationArea.HOME,
                    onClick = { area = LocationArea.HOME },
                    label = { Text(stringResource(R.string.area_home)) },
                )
                FilterChip(
                    selected = area == LocationArea.DOCK,
                    onClick = {
                        area = LocationArea.DOCK
                        row = 1
                        page = 1
                    },
                    label = { Text(stringResource(R.string.area_dock)) },
                )
                FilterChip(
                    selected = area == LocationArea.DRAWER,
                    onClick = { area = LocationArea.DRAWER },
                    label = { Text(stringResource(R.string.area_drawer)) },
                )
            }

            if (area != LocationArea.DOCK) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.editor_page_label), style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { if (page > 1) page-- }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "-")
                    }
                    Text("$page", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { if (page < 30) page++ }) {
                        Icon(Icons.Rounded.Add, contentDescription = "+")
                    }
                }
            }

            // Visual interactive grid picker
            Text(
                text = stringResource(R.string.editor_grid_hint, row, column),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (r in 1..effectiveRows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (c in 1..effectiveCols) {
                            val selected = r == row && c == column
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surface,
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        row = r
                                        column = c
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$r,$c",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text(stringResource(R.string.editor_folder_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (folderName.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.editor_folder_page_label), style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { if (folderPage > 1) folderPage-- }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "-")
                    }
                    Text("$folderPage", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { if (folderPage < 10) folderPage++ }) {
                        Icon(Icons.Rounded.Add, contentDescription = "+")
                    }
                }
            }

            Button(
                onClick = {
                    val app = selectedApp ?: return@Button
                    onSave(
                        AppLocationEntity(
                            packageName = app.packageName,
                            activity = app.activity,
                            userSerial = app.userSerial,
                            area = area,
                            page = page.coerceAtLeast(1),
                            row = row.coerceIn(1, effectiveRows),
                            column = column.coerceIn(1, effectiveCols),
                            folderName = folderName.trim().takeIf { it.isNotEmpty() },
                            folderPage = if (folderName.isNotBlank()) folderPage else null,
                            source = LocationSource.MANUAL,
                            updatedAt = System.currentTimeMillis(),
                            confirmed = true,
                        ),
                    )
                },
                enabled = selectedApp != null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.editor_save_manual))
            }

            val savedList = selectedApp?.locations.orEmpty()
            if (savedList.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.editor_existing_locations),
                    style = MaterialTheme.typography.titleSmall,
                )
                savedList.forEach { loc ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${loc.area.name} · P${loc.page} R${loc.row} C${loc.column}" +
                                (loc.folderName?.let { " · $it" } ?: "") +
                                " (${loc.source.name})",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        IconButton(onClick = { onDelete(loc.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
