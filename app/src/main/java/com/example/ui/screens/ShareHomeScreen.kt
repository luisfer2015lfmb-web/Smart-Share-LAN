package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.SharedFileEntity
import com.example.network.NetworkUtils
import com.example.ui.MainUiState
import com.example.ui.ServerStatus
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FileTypeBadge
import com.example.ui.components.FullscreenQrDialog
import com.example.ui.components.PulsingStatusDot
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ShareHomeScreen(
    state: MainUiState,
    onToggleServer: () -> Unit,
    onRefreshNetwork: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    onPickFiles: () -> Unit,
    onPickPhotos: () -> Unit,
    onSendNote: (String) -> Unit,
    onRemoveFile: (Long) -> Unit,
    onClearQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showQrInline by rememberSaveable { mutableStateOf(false) }
    var showQrModal by rememberSaveable { mutableStateOf(false) }
    var showNoteDialog by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = state.settings.deviceName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshNetwork,
                        modifier = Modifier.testTag("refresh_network_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh_network),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "server_hero") {
                ServerHeroCard(
                    state = state,
                    showQrInline = showQrInline,
                    onToggleServer = onToggleServer,
                    onCopyUrl = onCopyUrl,
                    onShareUrl = onShareUrl,
                    onToggleQrInline = { showQrInline = !showQrInline },
                    onExpandQr = { showQrModal = true }
                )
            }

            item(key = "quick_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Outlined.UploadFile,
                        label = stringResource(R.string.action_pick_files),
                        onClick = onPickFiles,
                        isPrimary = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_files_button")
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.PhotoLibrary,
                        label = stringResource(R.string.action_pick_photos),
                        onClick = onPickPhotos,
                        isPrimary = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_photos_button")
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.EditNote,
                        label = stringResource(R.string.action_new_note),
                        onClick = { showNoteDialog = true },
                        isPrimary = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_note_button")
                    )
                }
            }

            item(key = "queue_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.section_shared_queue),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = state.sharedFiles.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (state.sharedFiles.isNotEmpty()) {
                        TextButton(
                            onClick = onClearQueue,
                            modifier = Modifier.testTag("clear_queue_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_clear_all))
                        }
                    }
                }
            }

            if (state.sharedFiles.isEmpty()) {
                item(key = "empty_queue") {
                    EmptyStatePanel(
                        icon = Icons.Outlined.CloudUpload,
                        title = stringResource(R.string.empty_queue_title),
                        subtitle = stringResource(R.string.empty_queue_subtitle),
                        actionLabel = stringResource(R.string.action_pick_files),
                        onAction = onPickFiles
                    )
                }
            } else {
                items(items = state.sharedFiles, key = { it.id }) { file ->
                    SharedFileRowCard(
                        file = file,
                        onRemove = { onRemoveFile(file.id) }
                    )
                }
            }

            item(key = "bottom_space") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    val activeUrl = state.serverUrl
    if (showQrModal && activeUrl != null) {
        FullscreenQrDialog(
            url = activeUrl,
            qrBitmap = state.qrBitmap,
            pinCode = if (state.settings.requirePin) state.settings.pinCode else null,
            onCopyUrl = { onCopyUrl(activeUrl) },
            onDismiss = { showQrModal = false }
        )
    }

    if (showNoteDialog) {
        QuickNoteDialog(
            onDismiss = { showNoteDialog = false },
            onSend = { text ->
                onSendNote(text)
                showNoteDialog = false
            }
        )
    }
}

@Composable
private fun ServerHeroCard(
    state: MainUiState,
    showQrInline: Boolean,
    onToggleServer: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    onToggleQrInline: () -> Unit,
    onExpandQr: () -> Unit
) {
    val isLive = state.serverStatus == ServerStatus.RUNNING
    val isOffline = state.serverStatus == ServerStatus.OFFLINE
    val statusColor = when (state.serverStatus) {
        ServerStatus.RUNNING -> EmeraldLive
        ServerStatus.OFFLINE -> AmberTertiary
        ServerStatus.STARTING -> MaterialTheme.colorScheme.primary
        ServerStatus.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = stringResource(
        when (state.serverStatus) {
            ServerStatus.RUNNING -> R.string.server_status_live
            ServerStatus.OFFLINE -> R.string.server_status_offline
            ServerStatus.STARTING -> R.string.server_status_starting
            ServerStatus.STOPPED -> R.string.server_status_stopped
        }
    )
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_lan_banner_1798321938573)
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isLive) EmeraldLive.copy(alpha = 0.42f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(24.dp)
            ),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0B1120),
        tonalElevation = 4.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_lan_banner_1798321938573,
                contentDescription = stringResource(R.string.cd_network_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize(),
                alpha = if (isLive) 0.46f else 0.22f
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC0B1120),
                                Color(0xE60B1120),
                                Color(0xF50B1120)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        PulsingStatusDot(color = statusColor, isPulsing = isLive)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFEFF5FF)
                        )
                    }

                    Switch(
                        checked = isLive || state.serverStatus == ServerStatus.STARTING,
                        onCheckedChange = { onToggleServer() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF04201B),
                            checkedTrackColor = Color(0xFF00D1B2)
                        ),
                        modifier = Modifier.testTag("server_toggle_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val url = state.serverUrl
                if (url != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onCopyUrl(url) }
                            .border(
                                1.dp,
                                Color(0xFF22D3EE).copy(alpha = 0.35f),
                                RoundedCornerShape(14.dp)
                            )
                            .testTag("server_url_pill"),
                        color = Color(0xFF101D33).copy(alpha = 0.88f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = Color(0xFF22D3EE),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color(0xFFEFF5FF),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_url),
                                tint = Color(0xFF22D3EE),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.server_open_instruction),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9FB2D1),
                            modifier = Modifier.weight(1f)
                        )
                        if (state.settings.requirePin) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = AmberTertiary.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = AmberTertiary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.pin_badge_label, state.settings.pinCode),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberTertiary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onToggleQrInline,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF22D3EE),
                                contentColor = Color(0xFF04141F)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_qr_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (showQrInline) R.string.action_hide_qr else R.string.action_show_qr
                                ),
                                maxLines = 1
                            )
                        }
                        FilledTonalButton(
                            onClick = { onShareUrl(url) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFF1C2C47),
                                contentColor = Color(0xFFEFF5FF)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.cd_share_url),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_share_url),
                                maxLines = 1
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showQrInline && state.qrBitmap != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onExpandQr() }
                                    .testTag("inline_qr_surface")
                            ) {
                                state.qrBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = stringResource(R.string.cd_qr_code),
                                        modifier = Modifier
                                            .size(164.dp)
                                            .padding(10.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = onExpandQr) {
                                Text(
                                    text = stringResource(R.string.action_expand_qr),
                                    color = Color(0xFF22D3EE)
                                )
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = if (isOffline) AmberTertiary else Color(0xFF93A6C8),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(
                                if (isOffline) R.string.server_offline_instruction
                                else R.string.server_paused_instruction
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB7C7E1)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroStatChip(
                        text = stringResource(R.string.stats_files_count, state.sharedFiles.size),
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatChip(
                        text = stringResource(R.string.stats_downloads_count, state.totalDownloads),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF16243D).copy(alpha = 0.8f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFFDCE8FB),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    isPrimary: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isPrimary) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = if (isPrimary) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .border(
                width = 1.dp,
                color = if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            ),
        color = bgColor,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = if (isPrimary) 3.dp else 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SharedFileRowCard(
    file: SharedFileEntity,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileTypeBadge(
                mimeType = file.mimeType,
                fileName = file.name
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = NetworkUtils.formatBytes(file.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (file.downloadCount > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = file.downloadCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_shared_file_${file.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_remove_file),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickNoteDialog(
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.action_new_note),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.note_input_hint)) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_note_dialog_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onSend(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("quick_note_dialog_send")
            ) {
                Text(stringResource(R.string.action_send))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
