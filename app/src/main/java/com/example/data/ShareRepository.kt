package com.example.data

import kotlinx.coroutines.flow.Flow
import java.io.File

class ShareRepository(private val dao: ShareDao) {

    val sharedFiles: Flow<List<SharedFileEntity>> = dao.observeSharedFiles()
    val receivedFiles: Flow<List<ReceivedFileEntity>> = dao.observeReceivedFiles()
    val notes: Flow<List<LanNoteEntity>> = dao.observeNotes()
    val logs: Flow<List<TransferLogEntity>> = dao.observeLogs()

    suspend fun addSharedFile(
        uriString: String,
        name: String,
        sizeBytes: Long,
        mimeType: String
    ): Long = dao.insertSharedFile(
        SharedFileEntity(
            uriString = uriString,
            name = name,
            sizeBytes = sizeBytes,
            mimeType = mimeType
        )
    )

    suspend fun removeSharedFile(id: Long) = dao.deleteSharedFile(id)

    suspend fun clearSharedFiles() = dao.clearSharedFiles()

    suspend fun recordDownload(fileId: Long, name: String, sizeBytes: Long, peerIp: String) {
        dao.incrementDownloadCount(fileId)
        dao.insertLog(
            TransferLogEntity(
                direction = "SENT",
                itemType = "FILE",
                itemName = name,
                sizeBytes = sizeBytes,
                peerAddress = peerIp
            )
        )
    }

    suspend fun recordReceivedFile(
        file: File,
        displayName: String,
        sizeBytes: Long,
        mimeType: String,
        peerIp: String
    ) {
        dao.insertReceivedFile(
            ReceivedFileEntity(
                filePath = file.absolutePath,
                name = displayName,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                senderIp = peerIp
            )
        )
        dao.insertLog(
            TransferLogEntity(
                direction = "RECEIVED",
                itemType = "FILE",
                itemName = displayName,
                sizeBytes = sizeBytes,
                peerAddress = peerIp
            )
        )
    }

    suspend fun deleteReceivedFile(item: ReceivedFileEntity) {
        try {
            File(item.filePath).delete()
        } catch (_: Exception) {
        }
        dao.deleteReceivedFile(item.id)
    }

    suspend fun addNote(content: String, sender: String, isIncoming: Boolean) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        dao.insertNote(
            LanNoteEntity(
                content = trimmed,
                sender = sender,
                isIncoming = isIncoming
            )
        )
        dao.insertLog(
            TransferLogEntity(
                direction = if (isIncoming) "RECEIVED" else "SENT",
                itemType = "NOTE",
                itemName = trimmed.take(64),
                sizeBytes = trimmed.toByteArray(Charsets.UTF_8).size.toLong(),
                peerAddress = sender
            )
        )
    }

    suspend fun deleteNote(id: Long) = dao.deleteNote(id)

    suspend fun clearLogs() = dao.clearLogs()
}
