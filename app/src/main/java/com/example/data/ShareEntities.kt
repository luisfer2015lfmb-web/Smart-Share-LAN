package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "shared_files")
data class SharedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val downloadCount: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "received_files")
data class ReceivedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val filePath: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val senderIp: String,
    val receivedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "lan_notes")
data class LanNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val sender: String,
    val isIncoming: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "transfer_logs")
data class TransferLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: String, // "SENT" or "RECEIVED"
    val itemType: String,  // "FILE" or "NOTE"
    val itemName: String,
    val sizeBytes: Long,
    val peerAddress: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ShareDao {
    @Query("SELECT * FROM shared_files ORDER BY addedAt DESC")
    fun observeSharedFiles(): Flow<List<SharedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSharedFile(file: SharedFileEntity): Long

    @Query("UPDATE shared_files SET downloadCount = downloadCount + 1 WHERE id = :id")
    suspend fun incrementDownloadCount(id: Long)

    @Query("DELETE FROM shared_files WHERE id = :id")
    suspend fun deleteSharedFile(id: Long)

    @Query("DELETE FROM shared_files")
    suspend fun clearSharedFiles()

    @Query("SELECT * FROM received_files ORDER BY receivedAt DESC")
    fun observeReceivedFiles(): Flow<List<ReceivedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceivedFile(file: ReceivedFileEntity): Long

    @Query("DELETE FROM received_files WHERE id = :id")
    suspend fun deleteReceivedFile(id: Long)

    @Query("SELECT * FROM lan_notes ORDER BY createdAt DESC")
    fun observeNotes(): Flow<List<LanNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: LanNoteEntity): Long

    @Query("DELETE FROM lan_notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    @Query("SELECT * FROM transfer_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeLogs(): Flow<List<TransferLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: TransferLogEntity)

    @Query("DELETE FROM transfer_logs")
    suspend fun clearLogs()
}
