package com.localsend.tv.data.db

import androidx.room.*
import com.localsend.tv.data.model.DeviceHistoryEntity
import com.localsend.tv.data.model.ReceivedFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceivedFilesDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(file: ReceivedFileEntity)

    @Query("SELECT * FROM received_files ORDER BY receivedAt DESC")
    fun getAllFiles(): Flow<List<ReceivedFileEntity>>

    @Query("SELECT * FROM received_files WHERE status IN ('INCOMPLETE', 'FAILED') ORDER BY receivedAt DESC")
    fun getIncompleteFiles(): Flow<List<ReceivedFileEntity>>

    @Query("SELECT * FROM received_files WHERE status = 'COMPLETED' ORDER BY receivedAt DESC")
    fun getCompletedFiles(): Flow<List<ReceivedFileEntity>>

    @Query("DELETE FROM received_files WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE received_files SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)
}

@Dao
interface DeviceHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceHistoryEntity)

    @Query("SELECT * FROM device_history ORDER BY lastSeen DESC LIMIT 20")
    fun getRecentDevices(): Flow<List<DeviceHistoryEntity>>

    @Query("UPDATE device_history SET isTrusted = :trusted WHERE fingerprint = :fingerprint")
    suspend fun setTrusted(fingerprint: String, trusted: Boolean)
}

@Database(
    entities = [ReceivedFileEntity::class, DeviceHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LocalSendDatabase : RoomDatabase() {
    abstract fun receivedFilesDao(): ReceivedFilesDao
    abstract fun deviceHistoryDao(): DeviceHistoryDao
}
