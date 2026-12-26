package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.network.NetworkUtils
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GalleryMediaItem
import com.example.ui.components.GalleryMediaKind
import com.example.ui.components.GalleryMediaSource
import com.example.ui.components.MediaViewerDialog
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.FileAudioTint
import com.example.ui.theme.FileVideoTint
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.util.Locale

private val videoThumbCache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 48
}

@Composable
fun GalleryScreen(
    state: MainUiState,
    onAddMedia: () -> Unit,
    onCopyStreamUrl: (String) -> Unit,
    onShareMedia: (GalleryMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) }
    var activeViewerItem by remember { mutableStateOf<GalleryMediaItem?>(null) }

    val pinSuffix = remember(state.settings.requirePin, state.settings.pinCode) {
        if (state.settings.requirePin) {
            "?pin=${URLEncoder.encode(state.settings.pinCode, "UTF-8")}"
        } else {
            ""
        }
    }

    val allMedia = remember(state.sharedFiles, state.receivedFiles, state.serverUrl, pinSuffix) {
        val baseUrl = state.serverUrl
        val sharedItems = state.sharedFiles.mapNotNull { file ->
            val kind = classifyMedia(file.mimeType, file.name) ?: return@mapNotNull null
            GalleryMediaItem(
                id = file.id,
                source = GalleryMediaSource.SHARED,
                kind = kind,
                name = file.name,
                sizeBytes = file.sizeBytes,
                mimeType = effectiveMime(file.mimeType, file.name),
                localUri = Uri.parse(file.uriString),
                streamUrl = baseUrl?.let { "$it/stream/${file.id}$pinSuffix" },
                timestamp = file.addedAt
            )
        }
        val receivedItems = state.receivedFiles.mapNotNull { file ->
            val kind = classifyMedia(file.mimeType, file.name) ?: return@mapNotNull null
            val localFile = File(file.filePath)
            if (!localFile.exists()) return@mapNotNull null
            GalleryMediaItem(
                id = file.id,
                source = GalleryMediaSource.RECEIVED,
                kind = kind,
                name = file.name,
                sizeBytes = file.sizeBytes,
                mimeType = effectiveMime(file.mimeType, file.name),
                localUri = Uri.fromFile(localFile),
                streamUrl = baseUrl?.let { "$it/stream/received/${file.id}$pinSuffix" },
                timestamp = file.receivedAt
            )
        }
        (sharedItems + receivedItems).sortedByDescending { it.timestamp }
    }

    val filteredMedia = remember(allMedia, selectedFilter) {
        when (selectedFilter) {
            1 -> allMedia.filter { it.kind == GalleryMediaKind.PHOTO }
            2 -> allMedia.filter { it.kind == GalleryMediaKind.VIDEO }
            3 -> allMedia.filter { it.kind == GalleryMediaKind.AUDIO }
            else -> allMedia
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.nav_gallery),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.serverUrl != null) {
                            Icon(
                                imageVector = Icons.Rounded.Wifi,
                                contentDescription = null,
                                tint = EmeraldLive,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.gallery_stream_live),
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldLive
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.gallery_stream_local),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                FilledTonalButton(
                    onClick = onAddMedia,
                    modifier = Modifier.testTag("gallery_add_media_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.gallery_add_media))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val filterLabels = listOf(
                R.string.gallery_filter_all,
                R.string.gallery_filter_photos,
                R.string.gallery_filter_videos,
                R.string.gallery_filter_audio
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filterLabels.forEachIndexed { idx, labelRes ->
                    FilterChip(
                        selected = selectedFilter == idx,
                        onClick = { selectedFilter = idx },
                        label = { Text(stringResource(labelRes)) },
                        modifier = Modifier.testTag("gallery_filter_$idx")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredMedia.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.PermMedia,
                    title = stringResource(R.string.gallery_empty_title),
                    subtitle = stringResource(R.string.gallery_empty_subtitle),
                    actionLabel = stringResource(R.string.gallery_add_media),
                    onAction = onAddMedia
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(items = filteredMedia, key = { it.stableKey }) { item ->
                        GalleryMediaCard(
                            item = item,
                            onClick = { activeViewerItem = item }
                        )
                    }
                }
            }
        }
    }

    activeViewerItem?.let { current ->
        MediaViewerDialog(
            item = current,
            onCopyStreamUrl = onCopyStreamUrl,
            onShareItem = onShareMedia,
            onDismiss = { activeViewerItem = null }
        )
    }
}

@Composable
private fun GalleryMediaCard(
    item: GalleryMediaItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var videoThumb by remember(item.stableKey) {
        mutableStateOf(
            if (item.kind == GalleryMediaKind.VIDEO) {
                synchronized(videoThumbCache) { videoThumbCache[item.stableKey] }
            } else {
                null
            }
        )
    }

    if (item.kind == GalleryMediaKind.VIDEO && videoThumb == null) {
        LaunchedEffect(item.stableKey) {
            val loaded = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    if (item.localUri.scheme == "file" && item.localUri.path != null) {
                        retriever.setDataSource(item.localUri.path)
                    } else {
                        retriever.setDataSource(context, item.localUri)
                    }
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Exception) {
                    null
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
            }
            if (loaded != null) {
                synchronized(videoThumbCache) { videoThumbCache[item.stableKey] = loaded }
                videoThumb = loaded
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .testTag("gallery_card_${item.stableKey}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(Color(0xFF0A1222)),
                contentAlignment = Alignment.Center
            ) {
                when (item.kind) {
                    GalleryMediaKind.PHOTO -> {
                        AsyncImage(
                            model = item.localUri,
                            contentDescription = stringResource(R.string.cd_media_thumbnail),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    GalleryMediaKind.VIDEO -> {
                        val thumb = videoThumb
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = stringResource(R.string.cd_media_thumbnail),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.VideoFile,
                                contentDescription = null,
                                tint = FileVideoTint,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0xB30B1120))
                                .border(1.dp, Color(0x8022D3EE), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFFEFF5FF),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    GalleryMediaKind.AUDIO -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF1B1936), Color(0xFF0E1D33))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AudioFile,
                                contentDescription = null,
                                tint = FileAudioTint,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }
                }

                // Source badge
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xCC0B1120)
                ) {
                    Text(
                        text = stringResource(
                            if (item.source == GalleryMediaSource.SHARED) R.string.gallery_source_shared
                            else R.string.gallery_source_received
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.source == GalleryMediaSource.SHARED) {
                            Color(0xFF22D3EE)
                        } else {
                            EmeraldLive
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = NetworkUtils.formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

private fun classifyMedia(mimeType: String, name: String): GalleryMediaKind? {
    val effective = effectiveMime(mimeType, name).lowercase(Locale.ROOT)
    return when {
        effective.startsWith("image/") -> GalleryMediaKind.PHOTO
        effective.startsWith("video/") -> GalleryMediaKind.VIDEO
        effective.startsWith("audio/") -> GalleryMediaKind.AUDIO
        else -> null
    }
}

private fun effectiveMime(mimeType: String, name: String): String {
    val lower = mimeType.lowercase(Locale.ROOT)
    if (lower.startsWith("image/") || lower.startsWith("video/") || lower.startsWith("audio/")) {
        return mimeType
    }
    return NetworkUtils.guessMimeType(name)
}
