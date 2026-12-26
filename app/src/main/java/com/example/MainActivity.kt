package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.ServerStatus
import com.example.ui.ShareViewModel
import com.example.ui.components.GalleryMediaSource
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.NearbySettingsScreen
import com.example.ui.screens.ShareHomeScreen
import com.example.ui.theme.SmartShareTheme

private data class NavDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val Destinations = listOf(
    NavDestination(
        labelRes = R.string.nav_share,
        selectedIcon = Icons.Rounded.WifiTethering,
        unselectedIcon = Icons.Outlined.WifiTethering,
        testTag = "nav_tab_share"
    ),
    NavDestination(
        labelRes = R.string.nav_gallery,
        selectedIcon = Icons.Rounded.PhotoLibrary,
        unselectedIcon = Icons.Outlined.PhotoLibrary,
        testTag = "nav_tab_gallery"
    ),
    NavDestination(
        labelRes = R.string.nav_inbox,
        selectedIcon = Icons.Rounded.Inbox,
        unselectedIcon = Icons.Outlined.Inbox,
        testTag = "nav_tab_inbox"
    ),
    NavDestination(
        labelRes = R.string.nav_nearby,
        selectedIcon = Icons.Rounded.Radar,
        unselectedIcon = Icons.Outlined.Radar,
        testTag = "nav_tab_nearby"
    )
)

class MainActivity : ComponentActivity() {

    private val viewModel: ShareViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            // Keep screen awake only when user opts in and server is actively running
            DisposableEffect(state.settings.keepScreenOn, state.serverStatus) {
                if (state.settings.keepScreenOn && state.serverStatus == ServerStatus.RUNNING) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            SmartShareTheme(themeMode = state.settings.themeMode) {
                SmartShareAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    viewModel.addSharedUris(listOf(streamUri), persistPermission = false)
                } else {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let {
                        viewModel.sendNote(it)
                    }
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val uris: ArrayList<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!uris.isNullOrEmpty()) {
                    viewModel.addSharedUris(uris, persistPermission = false)
                }
            }
        }
    }
}

@Composable
private fun SmartShareAppRoot(viewModel: ShareViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val openDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSharedUris(uris, persistPermission = true)
        }
    }

    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSharedUris(uris, persistPermission = false)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val inboxBadgeCount = state.receivedFiles.size + state.notes.size

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Destinations.forEachIndexed { index, dest ->
                            val selected = selectedTab == index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = index },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (index == 2 && inboxBadgeCount > 0) {
                                                Badge { Text(inboxBadgeCount.coerceAtMost(99).toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Destinations.forEachIndexed { index, dest ->
                            val selected = selectedTab == index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = index },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (index == 2 && inboxBadgeCount > 0) {
                                                Badge { Text(inboxBadgeCount.coerceAtMost(99).toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("${dest.testTag}_rail")
                            )
                        }
                    }
                }

                when (selectedTab) {
                    0 -> ShareHomeScreen(
                        state = state,
                        onToggleServer = viewModel::toggleServer,
                        onRefreshNetwork = viewModel::refreshNetworkInfo,
                        onCopyUrl = { url ->
                            viewModel.copyToClipboard(
                                label = "Smart Share LAN URL",
                                text = url,
                                toastMessage = context.getString(R.string.msg_url_copied)
                            )
                        },
                        onShareUrl = { url -> viewModel.shareServerLink(context, url) },
                        onPickFiles = { openDocumentsLauncher.launch(arrayOf("*/*")) },
                        onPickPhotos = {
                            pickMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        onSendNote = viewModel::sendNote,
                        onRemoveFile = viewModel::removeSharedFile,
                        onClearQueue = viewModel::clearSharedQueue,
                        modifier = Modifier.weight(1f)
                    )

                    1 -> GalleryScreen(
                        state = state,
                        onAddMedia = {
                            pickMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        onCopyStreamUrl = { streamUrl ->
                            viewModel.copyToClipboard(
                                label = "LAN Stream URL",
                                text = streamUrl,
                                toastMessage = context.getString(R.string.msg_stream_url_copied)
                            )
                        },
                        onShareMedia = { mediaItem ->
                            viewModel.shareGalleryMedia(
                                context = context,
                                localUri = mediaItem.localUri,
                                name = mediaItem.name,
                                mimeType = mediaItem.mimeType,
                                isReceivedFile = mediaItem.source == GalleryMediaSource.RECEIVED
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )

                    2 -> InboxScreen(
                        state = state,
                        onSendNote = viewModel::sendNote,
                        onPasteClipboard = viewModel::readClipboardText,
                        onCopyNote = { text ->
                            viewModel.copyToClipboard(
                                label = "LAN Note",
                                text = text,
                                toastMessage = context.getString(R.string.msg_note_copied)
                            )
                        },
                        onDeleteNote = viewModel::deleteNote,
                        onOpenReceived = { viewModel.openReceivedFile(context, it) },
                        onShareReceived = { viewModel.shareReceivedFile(context, it) },
                        onSaveReceived = viewModel::saveReceivedToDownloads,
                        onDeleteReceived = viewModel::deleteReceivedFile,
                        modifier = Modifier.weight(1f)
                    )

                    3 -> NearbySettingsScreen(
                        state = state,
                        onToggleScan = viewModel::togglePeerScan,
                        onOpenPeer = { peer -> viewModel.openPeerPortal(context, peer) },
                        onUpdateDeviceName = viewModel::updateDeviceName,
                        onUpdatePort = viewModel::updatePort,
                        onUpdatePin = viewModel::updatePin,
                        onUpdateAutoStart = viewModel::updateAutoStart,
                        onUpdateKeepScreenOn = viewModel::updateKeepScreenOn,
                        onUpdateTheme = viewModel::updateThemeMode,
                        onClearHistory = viewModel::clearHistory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
