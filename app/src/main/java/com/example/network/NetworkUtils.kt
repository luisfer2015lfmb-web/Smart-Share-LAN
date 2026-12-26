package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.OpenableColumns
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NetworkUtils {

    data class LanAddressInfo(
        val ipAddress: String?,
        val interfaceName: String?,
        val isLocalNetwork: Boolean
    )

    fun detectLanAddress(context: Context): LanAddressInfo {
        val candidates = mutableListOf<Pair<String, String>>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                val addresses = nif.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (isPrivateIpv4(ip)) {
                            candidates.add(nif.name to ip)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to offline state
        }

        // Prefer Wi-Fi / hotspot / ethernet interfaces first
        val preferred = candidates.firstOrNull { (name, _) ->
            val lower = name.lowercase(Locale.ROOT)
            lower.startsWith("wlan") || lower.startsWith("ap") || lower.startsWith("swlan") || lower.startsWith("eth")
        } ?: candidates.firstOrNull()

        val hasWifiTransport = isWifiOrEthernetActive(context)
        return if (preferred != null) {
            LanAddressInfo(
                ipAddress = preferred.second,
                interfaceName = preferred.first,
                isLocalNetwork = true
            )
        } else {
            LanAddressInfo(
                ipAddress = null,
                interfaceName = null,
                isLocalNetwork = hasWifiTransport
            )
        }
    }

    private fun isWifiOrEthernetActive(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun isPrivateIpv4(ip: String): Boolean {
        val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        return when (parts[0]) {
            10 -> true
            192 -> parts[1] == 168
            172 -> parts[1] in 16..31
            else -> false
        }
    }

    fun defaultDeviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        val model = Build.MODEL.orEmpty().trim()
        return if (model.startsWith(manufacturer, ignoreCase = true) || manufacturer.isBlank()) {
            model.ifBlank { "Android Device" }
        } else {
            "$manufacturer $model"
        }.take(32)
    }

    fun sanitizeFilename(raw: String?): String {
        val base = raw.orEmpty()
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()
            .replace(Regex("[\\u0000-\\u001F<>:\"|?*]"), "_")
            .trimStart('.')
            .take(120)
        return base.ifBlank { "received_${System.currentTimeMillis()}.bin" }
    }

    fun uniqueTargetFile(directory: File, desiredName: String): File {
        val safe = sanitizeFilename(desiredName)
        var candidate = File(directory, safe)
        if (!candidate.exists()) return candidate

        val dot = safe.lastIndexOf('.')
        val stem = if (dot > 0) safe.substring(0, dot) else safe
        val ext = if (dot > 0) safe.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(directory, "$stem ($index)$ext")
            index++
        }
        return candidate
    }

    fun queryFileMetadata(context: Context, uri: Uri): Triple<String, Long, String> {
        var displayName = "shared_file"
        var sizeBytes = 0L
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        } catch (_: Exception) {
            // Use fallback metadata
        }
        val mime = context.contentResolver.getType(uri)
            ?: guessMimeType(displayName)
        return Triple(sanitizeFilename(displayName), sizeBytes, mime)
    }

    fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "json" -> "application/json"
                "md" -> "text/markdown"
                "csv" -> "text/csv"
                "zip" -> "application/zip"
                "pdf" -> "application/pdf"
                else -> "application/octet-stream"
            }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        val formatter = if (unitIndex == 0) DecimalFormat("#,##0") else DecimalFormat("#,##0.#")
        return "${formatter.format(value)} ${units[unitIndex]}"
    }

    fun formatTimestamp(epochMillis: Long): String {
        val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
        return sdf.format(Date(epochMillis))
    }

    fun jsonEscape(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format(Locale.ROOT, "\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }
}
