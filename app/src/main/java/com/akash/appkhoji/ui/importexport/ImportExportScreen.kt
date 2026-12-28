package com.akash.appkhoji.ui.importexport

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity
import com.akash.appkhoji.data.json.ImportMatchQuality
import com.akash.appkhoji.data.json.ImportMode
import com.akash.appkhoji.data.json.ImportPreviewEntry
import com.akash.appkhoji.data.json.JsonParseResult
import com.akash.appkhoji.data.json.LocationJsonCodec
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportExportScreen(
    apps: List<InstalledAppEntity>,
    locations: List<AppLocationEntity>,
    gridRows: Int,
    gridColumns: Int,
    onBack: () -> Unit,
    onCommitImport: (List<AppLocationEntity>, ImportMode) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var jsonInput by remember { mutableStateOf("") }
    var parseError by remember { mutableStateOf<String?>(null) }
    val previewEntries = remember { mutableStateListOf<ImportPreviewEntry>() }

    fun loadPreview(raw: String) {
        jsonInput = raw
        when (val result = LocationJsonCodec.parseAndValidate(raw)) {
            is JsonParseResult.Error -> {
                parseError = result.message
                previewEntries.clear()
            }
            is JsonParseResult.Success -> {
                parseError = null
                previewEntries.clear()
                previewEntries.addAll(LocationJsonCodec.buildPreview(result.payload, apps))
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val content = LocationJsonCodec.export(gridRows, gridColumns, apps, locations)
            context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
        }.onSuccess {
            scope.launch { snackbar.showSnackbar(context.getString(R.string.io_export_success)) }
        }.onFailure {
            scope.launch { snackbar.showSnackbar(context.getString(R.string.io_export_failed)) }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
        }.onSuccess { text ->
            loadPreview(text)
        }.onFailure {
            parseError = context.getString(R.string.io_import_read_failed)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.io_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // AI Prompt Card with privacy reminder
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.io_ai_title), style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.io_ai_privacy_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    Button(
                        onClick = {
                            val prompt = LocationJsonCodec.buildAiPrompt(
                                rows = gridRows,
                                columns = gridColumns,
                                installedLabels = apps.map { it.label }.distinct(),
                            )
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Appsearch AI Prompt", prompt))
                            scope.launch { snackbar.showSnackbar(context.getString(R.string.io_ai_copied)) }
                        },
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(modifier = Modifier.height(0.dp))
                        Text("  " + stringResource(R.string.io_copy_ai_prompt))
                    }
                }
            }

            // Export / Share
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.io_export_title, locations.size), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { exportLauncher.launch("appsearch-locations.json") }) {
                            Icon(Icons.Rounded.Upload, contentDescription = null)
                            Text("  " + stringResource(R.string.io_export_button))
                        }
                        OutlinedButton(
                            onClick = {
                                val text = LocationJsonCodec.export(gridRows, gridColumns, apps, locations)
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(send, context.getString(R.string.io_share_chooser)))
                            },
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                            Text("  " + stringResource(R.string.action_share))
                        }
                    }
                }
            }

            // Import
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.io_import_title), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Text("  " + stringResource(R.string.io_pick_file))
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                loadPreview(pasted)
                            },
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                            Text("  " + stringResource(R.string.io_paste_clipboard))
                        }
                    }

                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it },
                        label = { Text(stringResource(R.string.io_json_input_label)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedButton(
                        onClick = { loadPreview(jsonInput) },
                        enabled = jsonInput.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.io_preview_button))
                    }

                    parseError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            if (previewEntries.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.io_preview_title, previewEntries.size),
                    style = MaterialTheme.typography.titleMedium,
                )
                previewEntries.forEachIndexed { idx, entry ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = entry.accepted,
                                enabled = entry.parsedLocation != null,
                                onCheckedChange = { checked ->
                                    previewEntries[idx] = entry.copy(accepted = checked)
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.raw.name} → ${entry.matchedApp?.label ?: stringResource(R.string.io_unmatched)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = "${entry.raw.area} · P${entry.raw.page} R${entry.raw.row} C${entry.raw.column}" +
                                        (entry.raw.folder?.let { " · $it" } ?: "") +
                                        if (entry.quality == ImportMatchQuality.FUZZY) " · ${stringResource(R.string.io_fuzzy_confirm)}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                val selectedLocations = previewEntries.filter { it.accepted }.mapNotNull { it.parsedLocation }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onCommitImport(selectedLocations, ImportMode.MERGE)
                            previewEntries.clear()
                            scope.launch { snackbar.showSnackbar(context.getString(R.string.io_imported_count, selectedLocations.size)) }
                        },
                        enabled = selectedLocations.isNotEmpty(),
                    ) {
                        Text(stringResource(R.string.io_merge_button))
                    }
                    OutlinedButton(
                        onClick = {
                            onCommitImport(selectedLocations, ImportMode.REPLACE)
                            previewEntries.clear()
                            scope.launch { snackbar.showSnackbar(context.getString(R.string.io_imported_count, selectedLocations.size)) }
                        },
                        enabled = selectedLocations.isNotEmpty(),
                    ) {
                        Text(stringResource(R.string.io_replace_button))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
