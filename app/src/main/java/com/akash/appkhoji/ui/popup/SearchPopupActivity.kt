package com.akash.appkhoji.ui.popup

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.AppKhojiApp
import com.akash.appkhoji.MainActivity
import com.akash.appkhoji.R
import com.akash.appkhoji.data.prefs.AppPrefsState
import com.akash.appkhoji.domain.launcher.FindRequest
import com.akash.appkhoji.domain.search.AppSearchEngine
import com.akash.appkhoji.service.AppKhojiAccessibilityService
import com.akash.appkhoji.ui.components.AppIconImage
import com.akash.appkhoji.ui.theme.AppKhojiTheme
import kotlinx.coroutines.launch

/**
 * Transparent quick-search popup shared by Floating Bubble, Home Widget, and Quick Settings Tile.
 * Auto-opens keyboard immediately and dismisses when tapping outside or launching/locating an app.
 */
class SearchPopupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as AppKhojiApp).container

        setContent {
            val prefs by container.preferences.state.collectAsState(initial = AppPrefsState())
            val apps by container.appRepository.searchItems.collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()

            AppKhojiTheme {
                SearchPopupContent(
                    apps = apps,
                    iconLoader = container.iconLoader,
                    onDismiss = { finish() },
                    onOpenApp = { item ->
                        scope.launch {
                            container.appRepository.launchApp(item)
                            finish()
                        }
                    },
                    onWhereApp = { item ->
                        val service = AppKhojiAccessibilityService.activeInstance()
                        if (service != null) {
                            val twins = apps.filter {
                                it.packageName == item.packageName && it.userSerial != item.userSerial
                            }
                            service.startFind(
                                request = FindRequest(
                                    packageName = item.packageName,
                                    activity = item.activity,
                                    userSerial = item.userSerial,
                                    appLabel = item.label,
                                    savedLocations = item.locations,
                                    gridRows = prefs.gridRows,
                                    gridColumns = prefs.gridColumns,
                                    drawerEnabled = prefs.drawerEnabled,
                                    isDualApp = item.isDualApp,
                                    hasDualTwin = twins.isNotEmpty(),
                                    twinLocations = twins.flatMap { it.locations },
                                ),
                                onOpenFallback = {
                                    scope.launch { container.appRepository.launchApp(item) }
                                },
                            )
                        } else {
                            startActivity(Intent(this, MainActivity::class.java))
                        }
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchPopupContent(
    apps: List<com.akash.appkhoji.domain.search.AppSearchItem>,
    iconLoader: com.akash.appkhoji.data.apps.AppIconLoader,
    onDismiss: () -> Unit,
    onOpenApp: (com.akash.appkhoji.domain.search.AppSearchItem) -> Unit,
    onWhereApp: (com.akash.appkhoji.domain.search.AppSearchItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val results = remember(query, apps) { AppSearchEngine.search(query, apps).take(12) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(horizontal = 16.dp, vertical = 56.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    placeholder = { Text(stringResource(R.string.home_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { if (query.isNotEmpty()) query = "" else onDismiss() }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(results, key = { it.item.uniqueKey }) { res ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AppIconImage(
                                iconLoader = iconLoader,
                                packageName = res.item.packageName,
                                activity = res.item.activity,
                                userSerial = res.item.userSerial,
                                label = res.item.label,
                                size = 38.dp,
                            )
                            Text(
                                text = res.item.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            TextButton(
                                onClick = { onWhereApp(res.item) },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            FilledTonalButton(
                                onClick = { onOpenApp(res.item) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(stringResource(R.string.home_action_open))
                            }
                        }
                    }
                }
            }
        }
    }
}
