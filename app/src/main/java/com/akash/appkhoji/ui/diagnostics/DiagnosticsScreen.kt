package com.akash.appkhoji.ui.diagnostics

import android.content.Intent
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.R
import com.akash.appkhoji.data.diagnostics.DumpFileInfo
import com.akash.appkhoji.data.diagnostics.DumpRepository
import com.akash.appkhoji.data.diagnostics.NodeTreeDump
import com.akash.appkhoji.domain.model.AccessibilityHealth
import com.akash.appkhoji.ui.components.ServiceStatusBanner
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CaptureTagOption(val key: String, val labelRes: Int)

private val CAPTURE_TAGS = listOf(
    CaptureTagOption("home", R.string.diag_tag_home),
    CaptureTagOption("folder", R.string.diag_tag_folder),
    CaptureTagOption("large_folder", R.string.diag_tag_large_folder),
    CaptureTagOption("drawer", R.string.diag_tag_drawer),
    CaptureTagOption("app_vault", R.string.diag_tag_app_vault),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    health: AccessibilityHealth,
    overlayEnabled: Boolean,
    selectedTag: String,
    dumps: List<DumpFileInfo>,
    dumpRepository: DumpRepository,
    onBack: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOverlayToggle: (Boolean) -> Unit,
    onTagSelected: (String) -> Unit,
    onDeleteDump: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showClearDialog by remember { mutableStateOf(false) }
    var selectedDumpDetail by remember { mutableStateOf<NodeTreeDump?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diag_title)) },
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
            if (!health.isFullyActive) {
                ServiceStatusBanner(
                    health = health,
                    onFixClick = onOpenOnboarding,
                )
            }

            // Floating overlay toggle card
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
                        Text(
                            text = stringResource(R.string.diag_overlay_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = overlayEnabled,
                            onCheckedChange = onOverlayToggle,
                            enabled = health.isFullyActive || overlayEnabled,
                        )
                    }
                    Text(
                        text = stringResource(R.string.diag_overlay_card_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!health.isFullyActive) {
                        Text(
                            text = stringResource(R.string.diag_overlay_need_service),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Text(
                        text = stringResource(R.string.diag_tag_label),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CAPTURE_TAGS.forEach { option ->
                            FilterChip(
                                selected = selectedTag == option.key,
                                onClick = { onTagSelected(option.key) },
                                label = { Text(stringResource(option.labelRes)) },
                            )
                        }
                    }
                }
            }

            // Instructions card
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.diag_checklist_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.diag_checklist_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Saved dumps header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.diag_saved_title, dumps.size),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (dumps.isNotEmpty()) {
                    TextButton(onClick = { showClearDialog = true }) {
                        Text(stringResource(R.string.diag_clear_all))
                    }
                }
            }

            if (dumps.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = stringResource(R.string.diag_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                dumps.forEach { dumpInfo ->
                    DumpItemCard(
                        info = dumpInfo,
                        onClick = {
                            scope.launch {
                                selectedDumpDetail = dumpRepository.readDump(dumpInfo.fileName)
                            }
                        },
                        onShare = {
                            val uri = dumpRepository.getShareUri(dumpInfo.fileName) ?: return@DumpItemCard
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(intent, context.getString(R.string.diag_share_chooser)),
                            )
                        },
                        onDelete = { onDeleteDump(dumpInfo.fileName) },
                    )
                }
            }

            Text(
                text = stringResource(R.string.diag_path_note, dumpRepository.dumpDirectory.absolutePath),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.diag_clear_confirm_title)) },
            text = { Text(stringResource(R.string.diag_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    },
                ) {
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

    selectedDumpDetail?.let { detail ->
        DumpDetailDialog(
            dump = detail,
            onDismiss = { selectedDumpDetail = null },
        )
    }
}

@Composable
private fun DumpItemCard(
    info: DumpFileInfo,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val timeText = remember(info.modifiedAtMillis) {
        SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date(info.modifiedAtMillis))
    }
    val sizeText = remember(info.sizeBytes) {
        if (info.sizeBytes >= 1024) {
            String.format(Locale.US, "%.1f KB", info.sizeBytes / 1024f)
        } else {
            "${info.sizeBytes} B"
        }
    }

    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = info.captureTag.replace('_', ' ').uppercase(Locale.US),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$timeText · ${stringResource(R.string.diag_dump_size, sizeText)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.action_share),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            info.activePackageName?.let { pkg ->
                Text(
                    text = pkg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            info.summary?.let { s ->
                Text(
                    text = stringResource(
                        R.string.diag_dump_stats,
                        s.totalWindows,
                        s.totalNodes,
                        s.visibleNodes,
                        s.nodesWithTextOrDesc,
                        s.nodesWithViewId,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DumpDetailDialog(
    dump: NodeTreeDump,
    onDismiss: () -> Unit,
) {
    val noneText = stringResource(R.string.diag_detail_none)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diag_detail_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.diag_detail_package, dump.activePackageName ?: "-"),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(
                        R.string.diag_detail_screen,
                        dump.screenWidthPx,
                        dump.screenHeightPx,
                        dump.densityDpi,
                        dump.statusBarHeightPx,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(
                        R.string.diag_detail_counts,
                        dump.summary.totalNodes,
                        dump.summary.visibleNodes,
                        dump.summary.clickableNodes,
                        dump.summary.scrollableNodes,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.diag_detail_labels),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = dump.summary.sampleLabels.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: noneText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.diag_detail_view_ids),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = dump.summary.distinctViewIds.takeIf { it.isNotEmpty() }?.joinToString("\n") ?: noneText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}
