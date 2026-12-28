package com.akash.appkhoji.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.apps.AppIconLoader
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.domain.model.AccessibilityHealth
import com.akash.appkhoji.domain.search.AppSearchItem
import com.akash.appkhoji.domain.search.MatchType
import com.akash.appkhoji.domain.search.SearchResult
import com.akash.appkhoji.ui.components.AliasEditorDialog
import com.akash.appkhoji.ui.components.AppIconImage
import com.akash.appkhoji.ui.components.ServiceStatusBanner
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    query: String,
    uiState: HomeUiState,
    health: AccessibilityHealth,
    completedSteps: Int,
    totalSteps: Int,
    iconLoader: AppIconLoader,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onOpenApp: (AppSearchItem, () -> Unit) -> Unit,
    onWhereApp: (AppSearchItem) -> Unit,
    onSaveAliases: (AppSearchItem, List<String>, () -> Unit) -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenScan: () -> Unit = {},
    onOpenAllApps: () -> Unit = {},
    onOpenEditor: () -> Unit = {},
    onOpenImportExport: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editingItem by remember { mutableStateOf<AppSearchItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                actions = {
                    IconButton(onClick = onOpenOnboarding) {
                        val remaining = (totalSteps - completedSteps).coerceAtLeast(0)
                        if (remaining > 0) {
                            BadgedBox(
                                badge = { Badge { Text("$remaining") } },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Checklist,
                                    contentDescription = stringResource(R.string.home_nav_onboarding),
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = stringResource(R.string.home_nav_onboarding),
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.home_nav_settings),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!health.isFullyActive) {
                ServiceStatusBanner(
                    health = health,
                    onFixClick = onOpenOnboarding,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // Google-style rounded instant search bar (bound to synchronous Compose state)
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = {
                    Text(
                        text = stringResource(R.string.home_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = onClearQuery) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.home_clear_search),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = onOpenScan,
                    label = { Text(stringResource(R.string.home_nav_scan)) },
                    leadingIcon = { Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                AssistChip(
                    onClick = onOpenAllApps,
                    label = { Text(stringResource(R.string.home_nav_apps)) },
                    leadingIcon = { Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                AssistChip(
                    onClick = onOpenEditor,
                    label = { Text(stringResource(R.string.home_nav_editor)) },
                    leadingIcon = { Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                AssistChip(
                    onClick = onOpenImportExport,
                    label = { Text(stringResource(R.string.home_nav_io)) },
                    leadingIcon = { Icon(Icons.Rounded.DataObject, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }

            if (!uiState.isLoading) {
                Text(
                    text = if (query.isBlank()) {
                        stringResource(R.string.home_app_count_total, uiState.totalApps)
                    } else {
                        stringResource(R.string.home_app_count_results, uiState.results.size)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.home_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                uiState.results.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.home_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.home_empty_body, query),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = uiState.results,
                            key = { it.item.uniqueKey },
                        ) { result ->
                            AppResultRow(
                                result = result,
                                iconLoader = iconLoader,
                                showPackageSubtitle = result.item.label.trim().lowercase() in uiState.duplicateLabels,
                                onOpenClick = {
                                    onOpenApp(result.item) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.home_launch_failed, result.item.label),
                                            )
                                        }
                                    }
                                },
                                onWhereClick = {
                                    if (health.isFullyActive) {
                                        onWhereApp(result.item)
                                    } else {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.home_locate_phase3_note),
                                            )
                                        }
                                        onOpenOnboarding()
                                    }
                                },
                                onEditAliasesClick = { editingItem = result.item },
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    editingItem?.let { item ->
        AliasEditorDialog(
            item = item,
            onDismiss = { editingItem = null },
            onSave = { aliases ->
                editingItem = null
                onSaveAliases(item, aliases) {
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.alias_dialog_saved))
                    }
                }
            },
        )
    }
}

@Composable
private fun AppResultRow(
    result: SearchResult,
    iconLoader: AppIconLoader,
    showPackageSubtitle: Boolean,
    onOpenClick: () -> Unit,
    onWhereClick: () -> Unit,
    onEditAliasesClick: () -> Unit,
) {
    val item = result.item
    val matchBadgeRes = when (result.matchType) {
        MatchType.ALIAS -> R.string.home_match_alias
        MatchType.FUZZY -> R.string.home_match_fuzzy
        MatchType.INITIALS -> R.string.home_match_initials
        MatchType.TRANSLITERATION -> R.string.home_match_translit
        else -> null
    }

    ElevatedCard(
        onClick = onOpenClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIconImage(
                    iconLoader = iconLoader,
                    packageName = item.packageName,
                    activity = item.activity,
                    userSerial = item.userSerial,
                    label = item.label,
                    size = 44.dp,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.isDualApp) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = stringResource(R.string.home_dual_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (matchBadgeRes != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    text = stringResource(matchBadgeRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    val loc = item.locations.firstOrNull()
                    if (loc != null) {
                        val locText = when {
                            loc.area == LocationArea.DOCK -> stringResource(R.string.home_location_saved_dock, loc.column)
                            !loc.folderName.isNullOrBlank() -> stringResource(
                                R.string.home_location_saved_folder,
                                loc.page,
                                loc.folderName,
                            )
                            else -> stringResource(R.string.home_location_saved_home, loc.page, loc.row, loc.column)
                        }
                        Text(
                            text = locText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (showPackageSubtitle) {
                        Text(
                            text = item.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (item.aliases.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.home_aliases_preview, item.aliases.joinToString(", ")),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    onClick = onEditAliasesClick,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.home_action_edit_aliases),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(
                    onClick = onWhereClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(stringResource(R.string.home_action_where))
                }
                FilledTonalButton(
                    onClick = onOpenClick,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.home_action_open))
                }
            }
        }
    }
}
