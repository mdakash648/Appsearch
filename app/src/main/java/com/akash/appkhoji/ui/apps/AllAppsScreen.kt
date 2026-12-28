package com.akash.appkhoji.ui.apps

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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.apps.AppIconLoader
import com.akash.appkhoji.domain.search.AppSearchItem
import com.akash.appkhoji.ui.components.AppIconImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllAppsScreen(
    apps: List<AppSearchItem>,
    iconLoader: AppIconLoader,
    onBack: () -> Unit,
    onEditApp: (AppSearchItem) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.all_apps_title, apps.size)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(apps, key = { it.uniqueKey }) { app ->
                ElevatedCard(
                    onClick = { onEditApp(app) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppIconImage(iconLoader, app.packageName, app.activity, app.userSerial, app.label, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleSmall)
                            val locSummary = if (app.locations.isEmpty()) {
                                stringResource(R.string.all_apps_no_location)
                            } else {
                                app.locations.joinToString(" | ") { l ->
                                    "${l.area.name} P${l.page} R${l.row}C${l.column}" +
                                        (l.folderName?.let { " ($it)" } ?: "") +
                                        " [${l.source.name}]"
                                }
                            }
                            Text(
                                text = locSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onEditApp(app) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.editor_title))
                        }
                    }
                }
            }
        }
    }
}
