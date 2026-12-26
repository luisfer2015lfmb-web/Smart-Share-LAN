package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AppSettings
import com.example.data.LanNoteEntity
import com.example.data.ReceivedFileEntity
import com.example.data.SettingsStore
import com.example.data.ShareRepository
import com.example.data.SharedFileEntity
import com.example.data.ThemeMode
import com.example.data.TransferLogEntity
import com.example.network.LanDiscoveryManager
import com.example.network.LocalShareServer
import com.example.network.NearbyPeer
import com.example.network.NetworkUtils
import com.example.network.NoteSnapshot
import com.example.network.QrCodeGenerator
import com.example.network.ReceivedItemSnapshot
import com.example.network.ServerCallbacks
import com.example.network.SharedItemSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class ServerStatus {
    STOPPED,
    STARTING,
    RUNNING,
    OFFLINE
}

data class MainUiState(
    val serverStatus: ServerStatus = ServerStatus.STOPPED,
    val ipAddress: String? = null,
    val interfaceName: String? = null,
    val activePort: Int = 8080,
    val qrBitmap: Bitmap? = null,
    val settings: AppSettings = AppSettings(),
    val sharedFiles: List<SharedFileEntity> = emptyList(),
    val receivedFiles: List<ReceivedFileEntity> = emptyList(),
    val notes: List<LanNoteEntity> = emptyList(),
    val logs: List<TransferLogEntity> = emptyList(),
    val nearbyPeers: List<NearbyPeer> = emptyList(),
    val isScanningPeers: Boolean = false
) {
    val serverUrl: String?
        get() = if (serverStatus == ServerStatus.RUNNING && !ipAddress.isNullOrBlank()) {
            "http://$ipAddress:$activePort"
        } else {
            null
        }

    val totalDownloads: Int
        get() = sharedFiles.sumOf { it.downloadCount }
}

class ShareViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val repository = ShareRepository(database.shareDao())
    private val settingsStore = SettingsStore(appContext)
    private val discoveryManager = LanDiscoveryManager(appContext)

    private val _serverStatus = MutableStateFlow(ServerStatus.STOPPED)
    private val _ipAddress = MutableStateFlow<String?>(null)
    private val _interfaceName = MutableStateFlow<String?>(null)
    private val _activePort = MutableStateFlow(8080)
    private val _qrBitmap = MutableStateFlow<Bitmap?>(null)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    @Volatile
    private var latestSharedFiles: List<SharedFileEntity> = emptyList()

    @Volatile
    private var latestReceivedFiles: List<ReceivedFileEntity> = emptyList()

    @Volatile
    private var latestNotes: List<LanNoteEntity> = emptyList()

    @Volatile
    private var latestSettings: AppSettings = AppSettings()

    private val server = LocalShareServer(
        context = appContext,
        callbacks = object : ServerCallbacks {
            override fun getSharedFiles(): List<SharedItemSnapshot> = latestSharedFiles.map {
                SharedItemSnapshot(
                    id = it.id,
                    uriString = it.uriString,
                    name = it.name,
                    sizeBytes = it.sizeBytes,
                    mimeType = it.mimeType,
                    addedAt = it.addedAt
                )
            }

            override fun getReceivedFiles(): List<ReceivedItemSnapshot> = latestReceivedFiles.map {
                ReceivedItemSnapshot(
                    id = it.id,
                    filePath = it.filePath,
                    name = it.name,
                    sizeBytes = it.sizeBytes,
                    mimeType = it.mimeType,
                    senderIp = it.senderIp,
                    receivedAt = it.receivedAt
                )
            }

            override fun getNotes(): List<NoteSnapshot> = latestNotes.map {
                NoteSnapshot(
                    id = it.id,
                    content = it.content,
                    sender = it.sender,
                    createdAt = it.createdAt
                )
            }

            override fun getDeviceName(): String = latestSettings.deviceName

            override fun getRequiredPin(): String? =
                if (latestSettings.requirePin) latestSettings.pinCode else null

            override fun onFileDownloaded(item: SharedItemSnapshot, peerIp: String) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.recordDownload(item.id, item.name, item.sizeBytes, peerIp)
                }
            }

            override fun onFileUploaded(
                file: File,
                displayName: String,
                sizeBytes: Long,
                mimeType: String,
                peerIp: String
            ) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.recordReceivedFile(file, displayName, sizeBytes, mimeType, peerIp)
                    _messages.tryEmit(appContext.getString(R.string.msg_new_file_received, displayName))
                }
            }

            override fun onNoteReceived(content: String, peerIp: String) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.addNote(content = content, sender = peerIp, isIncoming = true)
                    _messages.tryEmit(appContext.getString(R.string.msg_new_note_received))
                }
            }
        }
    )

    val uiState: StateFlow<MainUiState> = combine(
        combine(
            _serverStatus,
            _ipAddress,
            _interfaceName,
            _activePort,
            _qrBitmap
        ) { status, ip, nif, port, qr ->
            ServerMeta(status, ip, nif, port, qr)
        },
        combine(
            settingsStore.settings,
            repository.sharedFiles,
            repository.receivedFiles,
            repository.notes,
            repository.logs
        ) { settings, shared, received, notes, logs ->
            DataBundle(settings, shared, received, notes, logs)
        },
        combine(
            discoveryManager.peers,
            discoveryManager.isScanning
        ) { peers, scanning ->
            peers to scanning
        }
    ) { serverMeta, data, discovery ->
        latestSettings = data.settings
        latestSharedFiles = data.shared
        latestReceivedFiles = data.received
        latestNotes = data.notes
        MainUiState(
            serverStatus = serverMeta.status,
            ipAddress = serverMeta.ip,
            interfaceName = serverMeta.interfaceName,
            activePort = serverMeta.port,
            qrBitmap = serverMeta.qr,
            settings = data.settings,
            sharedFiles = data.shared,
            receivedFiles = data.received,
            notes = data.notes,
            logs = data.logs,
            nearbyPeers = discovery.first,
            isScanningPeers = discovery.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MainUiState()
    )

    private data class ServerMeta(
        val status: ServerStatus,
        val ip: String?,
        val interfaceName: String?,
        val port: Int,
        val qr: Bitmap?
    )

    private data class DataBundle(
        val settings: AppSettings,
        val shared: List<SharedFileEntity>,
        val received: List<ReceivedFileEntity>,
        val notes: List<LanNoteEntity>,
        val logs: List<TransferLogEntity>
    )

    init {
        viewModelScope.launch {
            val initialSettings = settingsStore.settings.first()
            latestSettings = initialSettings
            refreshNetworkInfo()
            if (initialSettings.autoStartServer) {
                startServer()
            }
        }
    }

    fun refreshNetworkInfo() {
        val info = NetworkUtils.detectLanAddress(appContext)
        _ipAddress.value = info.ipAddress
        _interfaceName.value = info.interfaceName
        if (_serverStatus.value == ServerStatus.RUNNING) {
            if (info.ipAddress == null) {
                stopServer()
                _serverStatus.value = ServerStatus.OFFLINE
            } else {
                regenerateQr(info.ipAddress, _activePort.value)
            }
        }
    }

    fun toggleServer() {
        if (_serverStatus.value == ServerStatus.RUNNING || _serverStatus.value == ServerStatus.STARTING) {
            stopServer()
        } else {
            startServer()
        }
    }

    fun startServer() {
        viewModelScope.launch {
            val info = NetworkUtils.detectLanAddress(appContext)
            _ipAddress.value = info.ipAddress
            _interfaceName.value = info.interfaceName

            if (info.ipAddress == null) {
                _serverStatus.value = ServerStatus.OFFLINE
                _qrBitmap.value = null
                return@launch
            }

            _serverStatus.value = ServerStatus.STARTING
            val preferredPort = latestSettings.preferredPort
            val result = withContext(Dispatchers.IO) { server.start(preferredPort) }
            result.onSuccess { boundPort ->
                _activePort.value = boundPort
                _serverStatus.value = ServerStatus.RUNNING
                regenerateQr(info.ipAddress, boundPort)
                discoveryManager.registerService(latestSettings.deviceName, boundPort)
                if (boundPort != preferredPort) {
                    _messages.tryEmit(
                        appContext.getString(R.string.msg_port_fallback, preferredPort, boundPort)
                    )
                }
            }.onFailure {
                _serverStatus.value = ServerStatus.STOPPED
                _qrBitmap.value = null
                _messages.tryEmit("Unable to start local server")
            }
        }
    }

    fun stopServer() {
        server.stop()
        discoveryManager.unregisterService()
        _serverStatus.value = ServerStatus.STOPPED
        _qrBitmap.value = null
    }

    private fun regenerateQr(ip: String, port: Int) {
        viewModelScope.launch(Dispatchers.Default) {
            val url = "http://$ip:$port"
            _qrBitmap.value = QrCodeGenerator.generate(url, sizePx = 640)
        }
    }

    fun addSharedUris(uris: List<Uri>, persistPermission: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var count = 0
            for (uri in uris) {
                if (persistPermission) {
                    try {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Exception) {
                        // Some providers (e.g. Photo Picker) only allow temporary read grants
                    }
                }
                val (name, size, mime) = NetworkUtils.queryFileMetadata(appContext, uri)
                repository.addSharedFile(uri.toString(), name, size, mime)
                count++
            }
            if (count > 0) {
                _messages.tryEmit(appContext.getString(R.string.msg_files_added, count))
            }
        }
    }

    fun removeSharedFile(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeSharedFile(id)
        }
    }

    fun clearSharedQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearSharedFiles()
        }
    }

    fun sendNote(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.addNote(
                content = cleaned,
                sender = latestSettings.deviceName,
                isIncoming = false
            )
            _messages.tryEmit(appContext.getString(R.string.msg_note_saved))
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteNote(id)
        }
    }

    fun deleteReceivedFile(item: ReceivedFileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteReceivedFile(item)
        }
    }

    fun saveReceivedToDownloads(item: ReceivedFileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val source = File(item.filePath)
            if (!source.exists()) {
                _messages.tryEmit(appContext.getString(R.string.msg_save_failed))
                return@launch
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, item.name)
                        put(MediaStore.Downloads.MIME_TYPE, item.mimeType)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = appContext.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Cannot create download entry")
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(source).use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    downloadsDir.mkdirs()
                    val dest = NetworkUtils.uniqueTargetFile(downloadsDir, item.name)
                    FileInputStream(source).use { inp ->
                        FileOutputStream(dest).use { out -> inp.copyTo(out) }
                    }
                }
                _messages.tryEmit(appContext.getString(R.string.msg_file_saved_downloads, item.name))
            } catch (_: Exception) {
                _messages.tryEmit(appContext.getString(R.string.msg_save_failed))
            }
        }
    }

    fun openReceivedFile(context: Context, item: ReceivedFileEntity) {
        val file = File(item.filePath)
        if (!file.exists()) {
            _messages.tryEmit(appContext.getString(R.string.msg_open_failed))
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, item.name))
        } catch (_: Exception) {
            _messages.tryEmit(appContext.getString(R.string.msg_open_failed))
        }
    }

    fun shareReceivedFile(context: Context, item: ReceivedFileEntity) {
        val file = File(item.filePath)
        if (!file.exists()) {
            _messages.tryEmit(appContext.getString(R.string.msg_open_failed))
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, item.name))
        } catch (_: Exception) {
            _messages.tryEmit(appContext.getString(R.string.msg_open_failed))
        }
    }

    fun shareGalleryMedia(
        context: Context,
        localUri: Uri,
        name: String,
        mimeType: String,
        isReceivedFile: Boolean
    ) {
        try {
            val shareUri = if (isReceivedFile && localUri.scheme == "file" && localUri.path != null) {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(localUri.path!!)
                )
            } else {
                localUri
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, name))
        } catch (_: Exception) {
            _messages.tryEmit(appContext.getString(R.string.msg_open_failed))
        }
    }

    fun copyToClipboard(label: String, text: String, toastMessage: String) {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        _messages.tryEmit(toastMessage)
    }

    fun readClipboardText(): String {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        val clip = cm.primaryClip ?: return ""
        return if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(appContext).toString() else ""
    }

    fun shareServerLink(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        context.startActivity(Intent.createChooser(intent, appContext.getString(R.string.action_share_url)))
    }

    fun openPeerPortal(context: Context, peer: NearbyPeer) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(peer.url))
            context.startActivity(intent)
        } catch (_: Exception) {
            _messages.tryEmit(appContext.getString(R.string.msg_open_failed))
        }
    }

    fun togglePeerScan() {
        if (discoveryManager.isScanning.value) {
            discoveryManager.stopDiscovery()
        } else {
            discoveryManager.startDiscovery()
        }
    }

    fun updateDeviceName(name: String) {
        viewModelScope.launch {
            settingsStore.updateDeviceName(name)
            _messages.tryEmit(appContext.getString(R.string.msg_settings_saved))
            if (_serverStatus.value == ServerStatus.RUNNING) {
                discoveryManager.registerService(name.trim().take(32), _activePort.value)
            }
        }
    }

    fun updatePort(portText: String) {
        val port = portText.trim().toIntOrNull()
        if (port == null || port !in 1024..65535) {
            _messages.tryEmit(appContext.getString(R.string.msg_invalid_port))
            return
        }
        viewModelScope.launch {
            settingsStore.updatePreferredPort(port)
            _messages.tryEmit(appContext.getString(R.string.msg_settings_saved))
            if (_serverStatus.value == ServerStatus.RUNNING && port != _activePort.value) {
                startServer()
            }
        }
    }

    fun updatePin(required: Boolean, pinCode: String) {
        if (required && (pinCode.length != 4 || !pinCode.all(Char::isDigit))) {
            _messages.tryEmit(appContext.getString(R.string.msg_invalid_pin))
            return
        }
        viewModelScope.launch {
            settingsStore.updatePinConfig(required, pinCode)
            _messages.tryEmit(appContext.getString(R.string.msg_settings_saved))
        }
    }

    fun updateAutoStart(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateAutoStart(enabled) }
    }

    fun updateKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateKeepScreenOn(enabled) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.updateThemeMode(mode) }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearLogs()
            _messages.tryEmit(appContext.getString(R.string.msg_history_cleared))
        }
    }

    fun showMessage(text: String) {
        _messages.tryEmit(text)
    }

    override fun onCleared() {
        server.stop()
        discoveryManager.release()
        super.onCleared()
    }
}
