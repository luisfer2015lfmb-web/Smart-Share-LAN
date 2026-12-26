package com.example.ui.components

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.network.NetworkUtils
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.FileAudioTint
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.util.Locale

enum class GalleryMediaKind {
    PHOTO, VIDEO, AUDIO
}

enum class GalleryMediaSource {
    SHARED, RECEIVED
}

data class GalleryMediaItem(
    val id: Long,
    val source: GalleryMediaSource,
    val kind: GalleryMediaKind,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val localUri: Uri,
    val streamUrl: String?,
    val timestamp: Long
) {
    val stableKey: String
        get() = "${source.name}_$id"
}

@Composable
fun MediaViewerDialog(
    item: GalleryMediaItem,
    onCopyStreamUrl: (String) -> Unit,
    onShareItem: (GalleryMediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF070C17)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFEFF5FF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = NetworkUtils.formatBytes(item.sizeBytes),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = Color(0xFF9FB2D1)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (item.streamUrl != null) {
                                    EmeraldLive.copy(alpha = 0.2f)
                                } else {
                                    Color(0xFF23324D)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        tint = if (item.streamUrl != null) EmeraldLive else Color(0xFF9FB2D1),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(
                                            if (item.streamUrl != null) R.string.gallery_stream_live
                                            else R.string.gallery_stream_local
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.streamUrl != null) EmeraldLive else Color(0xFF9FB2D1)
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("media_viewer_close")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color(0xFFEFF5FF)
                        )
                    }
                }

                // Player / Viewer body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when (item.kind) {
                        GalleryMediaKind.PHOTO -> ZoomablePhotoViewer(item = item)
                        GalleryMediaKind.VIDEO -> StreamingVideoPlayer(item = item)
                        GalleryMediaKind.AUDIO -> StreamingAudioPlayer(item = item)
                    }
                }

                // Bottom action strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val streamUrl = item.streamUrl
                    if (streamUrl != null) {
                        FilledTonalButton(
                            onClick = { onCopyStreamUrl(streamUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_stream_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_copy_stream_url), maxLines = 1)
                        }
                    }
                    FilledTonalButton(
                        onClick = { onShareItem(item) },
                        modifier = Modifier
                            .weight(if (streamUrl != null) 0.7f else 1f)
                            .testTag("share_media_item_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhotoViewer(item: GalleryMediaItem) {
    var scale by remember(item.stableKey) { mutableFloatStateOf(1f) }
    var offset by remember(item.stableKey) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.stableKey) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.4f
                        }
                    }
                )
            }
            .pointerInput(item.stableKey) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    offset = if (nextScale > 1f) offset + pan else Offset.Zero
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = item.localUri,
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

@Composable
private fun StreamingVideoPlayer(item: GalleryMediaItem) {
    var isBuffering by remember(item.stableKey) { mutableStateOf(true) }
    var videoViewRef by remember(item.stableKey) { mutableStateOf<VideoView?>(null) }
    val playbackUri = remember(item.stableKey, item.streamUrl) {
        // Use HTTP byte-range stream URL if server is live so LAN streaming path is directly exercised
        item.streamUrl?.let { Uri.parse(it) } ?: item.localUri
    }

    DisposableEffect(item.stableKey) {
        onDispose {
            videoViewRef?.stopPlayback()
            videoViewRef = null
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("streaming_video_view"),
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setOnPreparedListener { mp ->
                        isBuffering = false
                        mp.isLooping = false
                        start()
                    }
                    setOnErrorListener { _, _, _ ->
                        // Fallback gracefully to direct local URI if stream URL failed
                        if (playbackUri != item.localUri) {
                            setVideoURI(item.localUri)
                            true
                        } else {
                            isBuffering = false
                            false
                        }
                    }
                    setVideoURI(playbackUri)
                    videoViewRef = this
                }
            }
        )

        if (isBuffering) {
            CircularProgressIndicator(
                color = Color(0xFF22D3EE),
                modifier = Modifier.size(44.dp)
            )
        }
    }
}

@Composable
private fun StreamingAudioPlayer(item: GalleryMediaItem) {
    val context = LocalContext.current
    var isPrepared by remember(item.stableKey) { mutableStateOf(false) }
    var isPlaying by remember(item.stableKey) { mutableStateOf(false) }
    var positionMs by remember(item.stableKey) { mutableIntStateOf(0) }
    var durationMs by remember(item.stableKey) { mutableIntStateOf(1) }

    val mediaPlayer = remember(item.stableKey) {
        MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
        }
    }

    DisposableEffect(item.stableKey, item.streamUrl) {
        var released = false
        try {
            val targetUri = item.streamUrl?.let { Uri.parse(it) } ?: item.localUri
            if (targetUri.scheme == "http" || targetUri.scheme == "https") {
                mediaPlayer.setDataSource(targetUri.toString())
            } else {
                mediaPlayer.setDataSource(context, targetUri)
            }
            mediaPlayer.setOnPreparedListener { mp ->
                if (!released) {
                    durationMs = mp.duration.coerceAtLeast(1)
                    isPrepared = true
                    mp.start()
                    isPlaying = true
                }
            }
            mediaPlayer.setOnCompletionListener {
                if (!released) {
                    isPlaying = false
                    positionMs = 0
                }
            }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                if (!released && item.streamUrl != null) {
                    try {
                        mediaPlayer.reset()
                        mediaPlayer.setDataSource(context, item.localUri)
                        mediaPlayer.prepareAsync()
                        true
                    } catch (_: Exception) {
                        false
                    }
                } else {
                    false
                }
            }
            mediaPlayer.prepareAsync()
        } catch (_: Exception) {
        }

        onDispose {
            released = true
            try {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
            } catch (_: Exception) {
            }
            try {
                mediaPlayer.release()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            positionMs = try {
                mediaPlayer.currentPosition
            } catch (_: Exception) {
                positionMs
            }
            delay(250L)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF131C31)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(FileAudioTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AudioFile,
                    contentDescription = null,
                    tint = FileAudioTint,
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFEFF5FF),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(18.dp))

            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { newVal ->
                    positionMs = newVal.toInt()
                    if (isPrepared) {
                        try {
                            mediaPlayer.seekTo(newVal.toInt())
                        } catch (_: Exception) {
                        }
                    }
                },
                valueRange = 0f..durationMs.toFloat(),
                enabled = isPrepared,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF22D3EE),
                    activeTrackColor = Color(0xFF22D3EE)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMillis(positionMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFF9FB2D1)
                )
                Text(
                    text = formatMillis(durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFF9FB2D1)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            FilledIconButton(
                onClick = {
                    if (!isPrepared) return@FilledIconButton
                    if (isPlaying) {
                        mediaPlayer.pause()
                        isPlaying = false
                    } else {
                        mediaPlayer.start()
                        isPlaying = true
                    }
                },
                enabled = isPrepared,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color(0xFF22D3EE),
                    contentColor = Color(0xFF04141F)
                ),
                modifier = Modifier
                    .size(64.dp)
                    .testTag("audio_play_pause_button")
            ) {
                if (!isPrepared) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color(0xFF04141F),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }
}

private fun formatMillis(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.ROOT, "%d:%02d", min, sec)
}
