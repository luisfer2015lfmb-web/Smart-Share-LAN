package com.example.network

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class SharedItemSnapshot(
    val id: Long,
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val addedAt: Long
)

data class ReceivedItemSnapshot(
    val id: Long,
    val filePath: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val senderIp: String,
    val receivedAt: Long
)

data class NoteSnapshot(
    val id: Long,
    val content: String,
    val sender: String,
    val createdAt: Long
)

interface ServerCallbacks {
    fun getSharedFiles(): List<SharedItemSnapshot>
    fun getReceivedFiles(): List<ReceivedItemSnapshot>
    fun getNotes(): List<NoteSnapshot>
    fun getDeviceName(): String
    fun getRequiredPin(): String?
    fun onFileDownloaded(item: SharedItemSnapshot, peerIp: String)
    fun onFileUploaded(file: File, displayName: String, sizeBytes: Long, mimeType: String, peerIp: String)
    fun onNoteReceived(content: String, peerIp: String)
}

class LocalShareServer(
    private val context: Context,
    private val callbacks: ServerCallbacks
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    var activePort: Int = -1
        private set

    val isRunning: Boolean
        get() = serverSocket != null && !(serverSocket?.isClosed ?: true)

    fun start(preferredPort: Int): Result<Int> {
        stop()
        val portsToTry = buildList {
            add(preferredPort.coerceIn(1024, 65535))
            for (offset in 1..10) {
                val p = preferredPort + offset
                if (p in 1024..65535) add(p)
            }
            add(0)
        }

        var lastError: Exception? = null
        for (port in portsToTry) {
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress("0.0.0.0", port))
                serverSocket = socket
                activePort = socket.localPort
                acceptJob = scope.launch { acceptLoop(socket) }
                return Result.success(activePort)
            } catch (e: Exception) {
                lastError = e
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Unable to bind LAN port"))
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        activePort = -1
    }

    private suspend fun acceptLoop(server: ServerSocket) {
        while (scope.isActive && !server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: Exception) {
                break
            }
            scope.launch {
                client.use { handleClient(it) }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        val peerIp = socket.inetAddress?.hostAddress ?: "LAN Peer"
        try {
            socket.soTimeout = 30_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())

            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                sendText(output, 400, "Bad Request", "text/plain", "Malformed request")
                return
            }

            val method = parts[0].uppercase(Locale.ROOT)
            val fullTarget = parts[1]
            val path = fullTarget.substringBefore('?')
            val query = fullTarget.substringAfter('?', "")
            val queryParams = parseQueryParams(query)

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                }
            }

            if (method == "OPTIONS") {
                output.write(
                    (
                        "HTTP/1.1 204 No Content\r\n" +
                            "Access-Control-Allow-Origin: *\r\n" +
                            "Access-Control-Allow-Methods: GET, HEAD, POST, OPTIONS\r\n" +
                            "Access-Control-Allow-Headers: Content-Type, X-Filename, X-Share-Pin, Range\r\n" +
                            "Access-Control-Expose-Headers: Accept-Ranges, Content-Range, Content-Length\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(StandardCharsets.US_ASCII)
                )
                output.flush()
                return
            }

            if ((method == "GET" || method == "HEAD") && (path == "/" || path == "/index.html")) {
                val html = WebPortalHtml.buildPortalPage(
                    deviceName = callbacks.getDeviceName(),
                    requiresPin = !callbacks.getRequiredPin().isNullOrBlank()
                )
                sendText(output, 200, "OK", "text/html; charset=utf-8", html, headOnly = method == "HEAD")
                return
            }

            if (method == "GET" && path == "/api/info") {
                val json = buildString {
                    append("{")
                    append("\"deviceName\":\"").append(NetworkUtils.jsonEscape(callbacks.getDeviceName())).append("\",")
                    append("\"requiresPin\":").append(!callbacks.getRequiredPin().isNullOrBlank()).append(",")
                    append("\"sharedCount\":").append(callbacks.getSharedFiles().size).append(",")
                    append("\"receivedCount\":").append(callbacks.getReceivedFiles().size).append(",")
                    append("\"port\":").append(activePort)
                    append("}")
                }
                sendText(output, 200, "OK", "application/json; charset=utf-8", json)
                return
            }

            val requiredPin = callbacks.getRequiredPin()
            if (!requiredPin.isNullOrBlank()) {
                val providedPin = headers["x-share-pin"] ?: queryParams["pin"]
                if (providedPin != requiredPin) {
                    sendText(output, 401, "Unauthorized", "application/json", "{\"error\":\"PIN required\"}")
                    return
                }
            }

            val isReadMethod = method == "GET" || method == "HEAD"
            when {
                method == "GET" && path == "/api/files" -> handleListFiles(output)
                method == "GET" && path == "/api/media" -> handleListMedia(output)
                isReadMethod && path.startsWith("/stream/received/") -> {
                    val id = path.removePrefix("/stream/received/").toLongOrNull()
                    if (id == null) {
                        sendText(output, 404, "Not Found", "text/plain", "Invalid media ID")
                    } else {
                        handleStreamReceived(output, id, headers["range"], method == "HEAD")
                    }
                }
                isReadMethod && path.startsWith("/stream/") -> {
                    val id = path.removePrefix("/stream/").toLongOrNull()
                    if (id == null) {
                        sendText(output, 404, "Not Found", "text/plain", "Invalid media ID")
                    } else {
                        handleStreamShared(output, id, headers["range"], method == "HEAD")
                    }
                }
                isReadMethod && path.startsWith("/download/received/") -> {
                    val id = path.removePrefix("/download/received/").toLongOrNull()
                    if (id == null) {
                        sendText(output, 404, "Not Found", "text/plain", "Invalid file ID")
                    } else {
                        handleDownloadReceived(output, id, method == "HEAD")
                    }
                }
                isReadMethod && path.startsWith("/download/") -> {
                    val id = path.removePrefix("/download/").toLongOrNull()
                    if (id == null) {
                        sendText(output, 404, "Not Found", "text/plain", "Invalid file ID")
                    } else {
                        handleDownloadFile(output, id, peerIp, method == "HEAD")
                    }
                }
                method == "GET" && path == "/api/notes" -> handleListNotes(output)
                method == "POST" && path == "/api/notes" -> handlePostNote(input, output, headers, peerIp)
                method == "POST" && path == "/api/upload" -> handleUploadFile(input, output, headers, peerIp)
                else -> sendText(output, 404, "Not Found", "text/plain", "Endpoint not found")
            }
        } catch (_: Exception) {
            // Peer closed connection early
        }
    }

    private fun handleListFiles(output: BufferedOutputStream) {
        val files = callbacks.getSharedFiles()
        val json = buildString {
            append("[")
            files.forEachIndexed { idx, item ->
                if (idx > 0) append(",")
                append("{")
                append("\"id\":").append(item.id).append(",")
                append("\"name\":\"").append(NetworkUtils.jsonEscape(item.name)).append("\",")
                append("\"size\":").append(item.sizeBytes).append(",")
                append("\"mime\":\"").append(NetworkUtils.jsonEscape(item.mimeType)).append("\",")
                append("\"addedAt\":").append(item.addedAt)
                append("}")
            }
            append("]")
        }
        sendText(output, 200, "OK", "application/json; charset=utf-8", json)
    }

    private fun handleListMedia(output: BufferedOutputStream) {
        val sharedMedia = callbacks.getSharedFiles().filter { isStreamableMedia(it.mimeType, it.name) }
        val receivedMedia = callbacks.getReceivedFiles().filter { isStreamableMedia(it.mimeType, it.name) }

        val entries = mutableListOf<String>()
        sharedMedia.forEach { item ->
            entries.add(
                buildString {
                    append("{")
                    append("\"source\":\"shared\",")
                    append("\"id\":").append(item.id).append(",")
                    append("\"name\":\"").append(NetworkUtils.jsonEscape(item.name)).append("\",")
                    append("\"size\":").append(item.sizeBytes).append(",")
                    append("\"mime\":\"").append(NetworkUtils.jsonEscape(effectiveMediaMime(item.mimeType, item.name))).append("\",")
                    append("\"streamPath\":\"/stream/").append(item.id).append("\",")
                    append("\"downloadPath\":\"/download/").append(item.id).append("\",")
                    append("\"addedAt\":").append(item.addedAt)
                    append("}")
                }
            )
        }
        receivedMedia.forEach { item ->
            entries.add(
                buildString {
                    append("{")
                    append("\"source\":\"received\",")
                    append("\"id\":").append(item.id).append(",")
                    append("\"name\":\"").append(NetworkUtils.jsonEscape(item.name)).append("\",")
                    append("\"size\":").append(item.sizeBytes).append(",")
                    append("\"mime\":\"").append(NetworkUtils.jsonEscape(effectiveMediaMime(item.mimeType, item.name))).append("\",")
                    append("\"streamPath\":\"/stream/received/").append(item.id).append("\",")
                    append("\"downloadPath\":\"/download/received/").append(item.id).append("\",")
                    append("\"addedAt\":").append(item.receivedAt)
                    append("}")
                }
            )
        }
        sendText(output, 200, "OK", "application/json; charset=utf-8", "[${entries.joinToString(",")}]")
    }

    private fun handleListNotes(output: BufferedOutputStream) {
        val notes = callbacks.getNotes()
        val json = buildString {
            append("[")
            notes.forEachIndexed { idx, note ->
                if (idx > 0) append(",")
                append("{")
                append("\"id\":").append(note.id).append(",")
                append("\"content\":\"").append(NetworkUtils.jsonEscape(note.content)).append("\",")
                append("\"sender\":\"").append(NetworkUtils.jsonEscape(note.sender)).append("\",")
                append("\"createdAt\":").append(note.createdAt)
                append("}")
            }
            append("]")
        }
        sendText(output, 200, "OK", "application/json; charset=utf-8", json)
    }

    private fun handleStreamShared(
        output: BufferedOutputStream,
        fileId: Long,
        rangeHeader: String?,
        headOnly: Boolean
    ) {
        val item = callbacks.getSharedFiles().firstOrNull { it.id == fileId }
        if (item == null) {
            sendText(output, 404, "Not Found", "text/plain", "Media no longer shared")
            return
        }
        val uri = Uri.parse(item.uriString)
        val mime = effectiveMediaMime(item.mimeType, item.name)
        val totalSize = resolveContentSize(uri, item.sizeBytes)

        if (totalSize > 0L && !rangeHeader.isNullOrBlank()) {
            val range = parseByteRange(rangeHeader, totalSize)
            if (range == null) {
                output.write(
                    (
                        "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                            "Content-Range: bytes */$totalSize\r\n" +
                            "Accept-Ranges: bytes\r\n" +
                            "Access-Control-Allow-Origin: *\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(StandardCharsets.US_ASCII)
                )
                output.flush()
                return
            }

            val (start, end) = range
            val contentLength = (end - start) + 1L
            val header = buildString {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Type: $mime\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Range: bytes $start-$end/$totalSize\r\n")
                append("Content-Length: $contentLength\r\n")
                append("Cache-Control: no-cache\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(header.toByteArray(StandardCharsets.US_ASCII))
            if (!headOnly) {
                streamUriRange(uri, start, contentLength, output)
            }
            output.flush()
            return
        }

        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mime\r\n")
            append("Accept-Ranges: bytes\r\n")
            if (totalSize > 0L) append("Content-Length: $totalSize\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (!headOnly) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                copyStream(stream, output, Long.MAX_VALUE)
            }
        }
        output.flush()
    }

    private fun handleStreamReceived(
        output: BufferedOutputStream,
        fileId: Long,
        rangeHeader: String?,
        headOnly: Boolean
    ) {
        val item = callbacks.getReceivedFiles().firstOrNull { it.id == fileId }
        val file = item?.let { File(it.filePath) }
        if (item == null || file == null || !file.exists()) {
            sendText(output, 404, "Not Found", "text/plain", "Media file not found")
            return
        }

        val totalSize = file.length()
        val mime = effectiveMediaMime(item.mimeType, item.name)
        val range = if (!rangeHeader.isNullOrBlank()) parseByteRange(rangeHeader, totalSize) else null

        if (!rangeHeader.isNullOrBlank() && range == null) {
            output.write(
                (
                    "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                        "Content-Range: bytes */$totalSize\r\n" +
                        "Accept-Ranges: bytes\r\n" +
                        "Access-Control-Allow-Origin: *\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(StandardCharsets.US_ASCII)
            )
            output.flush()
            return
        }

        val start = range?.first ?: 0L
        val end = range?.second ?: (totalSize - 1L).coerceAtLeast(0L)
        val contentLength = if (totalSize == 0L) 0L else (end - start) + 1L
        val header = buildString {
            if (range != null) {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Range: bytes $start-$end/$totalSize\r\n")
            } else {
                append("HTTP/1.1 200 OK\r\n")
            }
            append("Content-Type: $mime\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Length: $contentLength\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (!headOnly && contentLength > 0L) {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray(32 * 1024)
                var remaining = contentLength
                while (remaining > 0L) {
                    val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    remaining -= read
                }
            }
        }
        output.flush()
    }

    private fun handleDownloadReceived(
        output: BufferedOutputStream,
        fileId: Long,
        headOnly: Boolean
    ) {
        val item = callbacks.getReceivedFiles().firstOrNull { it.id == fileId }
        val file = item?.let { File(it.filePath) }
        if (item == null || file == null || !file.exists()) {
            sendText(output, 404, "Not Found", "text/plain", "File not found")
            return
        }
        val safeName = NetworkUtils.sanitizeFilename(item.name).replace("\"", "_")
        val totalSize = file.length()
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${item.mimeType.ifBlank { "application/octet-stream" }}\r\n")
            append("Content-Disposition: attachment; filename=\"$safeName\"\r\n")
            append("Content-Length: $totalSize\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (!headOnly) {
            file.inputStream().use { copyStream(it, output, totalSize) }
        }
        output.flush()
    }

    private fun handleDownloadFile(
        output: BufferedOutputStream,
        fileId: Long,
        peerIp: String,
        headOnly: Boolean
    ) {
        val item = callbacks.getSharedFiles().firstOrNull { it.id == fileId }
        if (item == null) {
            sendText(output, 404, "Not Found", "text/plain", "File no longer shared")
            return
        }

        val uri = Uri.parse(item.uriString)
        val totalSize = resolveContentSize(uri, item.sizeBytes)
        val inputStream = if (headOnly) null else try {
            context.contentResolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        }
        if (!headOnly && inputStream == null) {
            sendText(output, 404, "Not Found", "text/plain", "Unable to read shared file")
            return
        }

        val safeName = NetworkUtils.sanitizeFilename(item.name).replace("\"", "_")
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${item.mimeType.ifBlank { "application/octet-stream" }}\r\n")
            append("Content-Disposition: attachment; filename=\"$safeName\"\r\n")
            if (totalSize > 0L) append("Content-Length: $totalSize\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (!headOnly && inputStream != null) {
            inputStream.use { stream ->
                copyStream(stream, output, Long.MAX_VALUE)
            }
            callbacks.onFileDownloaded(item, peerIp)
        }
        output.flush()
    }

    private fun resolveContentSize(uri: Uri, fallback: Long): Long {
        if (fallback > 0L) return fallback
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                val len = afd.length
                if (len > 0L) len else fallback
            } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun streamUriRange(uri: Uri, start: Long, length: Long, output: BufferedOutputStream) {
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                var toSkip = start
                val skipBuf = ByteArray(16 * 1024)
                while (toSkip > 0L) {
                    val skipped = stream.skip(toSkip)
                    if (skipped > 0L) {
                        toSkip -= skipped
                    } else {
                        val read = stream.read(skipBuf, 0, minOf(toSkip, skipBuf.size.toLong()).toInt())
                        if (read <= 0) return
                        toSkip -= read
                    }
                }
                copyStream(stream, output, length)
            }
        } catch (_: Exception) {
        }
    }

    private fun copyStream(input: InputStream, output: BufferedOutputStream, maxBytes: Long) {
        val buffer = ByteArray(32 * 1024)
        var remaining = maxBytes
        while (remaining > 0L) {
            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read <= 0) break
            output.write(buffer, 0, read)
            if (maxBytes != Long.MAX_VALUE) remaining -= read
        }
    }

    private fun parseByteRange(rangeHeader: String, totalSize: Long): Pair<Long, Long>? {
        val value = rangeHeader.trim()
        if (!value.startsWith("bytes=", ignoreCase = true) || totalSize <= 0L) return null
        val spec = value.substring(6).substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val startStr = spec.substring(0, dash).trim()
        val endStr = spec.substring(dash + 1).trim()
        return if (startStr.isEmpty()) {
            val suffix = endStr.toLongOrNull() ?: return null
            if (suffix <= 0L) return null
            val start = (totalSize - suffix).coerceAtLeast(0L)
            start to (totalSize - 1L)
        } else {
            val start = startStr.toLongOrNull() ?: return null
            if (start < 0L || start >= totalSize) return null
            val end = if (endStr.isEmpty()) totalSize - 1L else (endStr.toLongOrNull() ?: return null)
            if (end < start) return null
            start to minOf(end, totalSize - 1L)
        }
    }

    private fun isStreamableMedia(mimeType: String, name: String): Boolean {
        val effective = effectiveMediaMime(mimeType, name)
        return effective.startsWith("image/") ||
            effective.startsWith("video/") ||
            effective.startsWith("audio/")
    }

    private fun effectiveMediaMime(mimeType: String, name: String): String {
        val lower = mimeType.lowercase(Locale.ROOT)
        if (lower.startsWith("image/") || lower.startsWith("video/") || lower.startsWith("audio/")) {
            return mimeType
        }
        return NetworkUtils.guessMimeType(name)
    }

    private fun handlePostNote(
        input: BufferedInputStream,
        output: BufferedOutputStream,
        headers: Map<String, String>,
        peerIp: String
    ) {
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength <= 0 || contentLength > 128 * 1024) {
            sendText(output, 400, "Bad Request", "application/json", "{\"error\":\"Invalid note size\"}")
            return
        }
        val bodyBytes = readExactBytes(input, contentLength)
        val text = String(bodyBytes, StandardCharsets.UTF_8).trim()
        if (text.isEmpty()) {
            sendText(output, 400, "Bad Request", "application/json", "{\"error\":\"Empty note\"}")
            return
        }
        callbacks.onNoteReceived(text, peerIp)
        sendText(output, 201, "Created", "application/json", "{\"ok\":true}")
    }

    private fun handleUploadFile(
        input: BufferedInputStream,
        output: BufferedOutputStream,
        headers: Map<String, String>,
        peerIp: String
    ) {
        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
        if (contentLength <= 0L) {
            sendText(output, 400, "Bad Request", "application/json", "{\"error\":\"Missing Content-Length\"}")
            return
        }

        val rawNameHeader = headers["x-filename"]
        val decodedName = try {
            if (!rawNameHeader.isNullOrBlank()) URLDecoder.decode(rawNameHeader, "UTF-8") else null
        } catch (_: Exception) {
            rawNameHeader
        }
        val mime = headers["content-type"]?.substringBefore(';')?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: NetworkUtils.guessMimeType(decodedName.orEmpty())

        val receivedDir = File(context.filesDir, "received").apply { mkdirs() }
        val targetFile = NetworkUtils.uniqueTargetFile(receivedDir, decodedName.orEmpty())

        var totalWritten = 0L
        try {
            FileOutputStream(targetFile).use { fos ->
                val buffer = ByteArray(16 * 1024)
                var remaining = contentLength
                while (remaining > 0L) {
                    val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                    val read = input.read(buffer, 0, toRead)
                    if (read <= 0) break
                    fos.write(buffer, 0, read)
                    remaining -= read
                    totalWritten += read
                }
            }
        } catch (_: Exception) {
            targetFile.delete()
            sendText(output, 500, "Internal Server Error", "application/json", "{\"error\":\"Write failed\"}")
            return
        }

        callbacks.onFileUploaded(
            file = targetFile,
            displayName = targetFile.name,
            sizeBytes = totalWritten,
            mimeType = mime,
            peerIp = peerIp
        )
        sendText(
            output,
            201,
            "Created",
            "application/json",
            "{\"ok\":true,\"name\":\"${NetworkUtils.jsonEscape(targetFile.name)}\",\"size\":$totalWritten}"
        )
    }

    private fun readAsciiLine(input: InputStream): String? {
        val sb = StringBuilder()
        var foundAny = false
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (foundAny) sb.toString() else null
            }
            foundAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > 8192) break
        }
        return sb.toString()
    }

    private fun readExactBytes(input: InputStream, length: Int): ByteArray {
        val baos = ByteArrayOutputStream(length)
        val buffer = ByteArray(minOf(length, 8192))
        var remaining = length
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(remaining, buffer.size))
            if (read <= 0) break
            baos.write(buffer, 0, read)
            remaining -= read
        }
        return baos.toByteArray()
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun sendText(
        output: BufferedOutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: String,
        headOnly: Boolean = false
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (!headOnly) {
            output.write(bytes)
        }
        output.flush()
    }
}
