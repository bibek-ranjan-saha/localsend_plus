package com.localsend.tv.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// ─── Protocol Models ──────────────────────────────────────────────────────────

@JsonClass(generateAdapter = true)
data class DeviceInfo(
    @Json(name = "alias") val alias: String,
    @Json(name = "version") val version: String = "2.0",
    @Json(name = "deviceModel") val deviceModel: String? = null,
    @Json(name = "deviceType") val deviceType: String = "tv",
    @Json(name = "fingerprint") val fingerprint: String,
    @Json(name = "port") val port: Int = 53317,
    @Json(name = "protocol") val protocol: String = "http",
    @Json(name = "download") val download: Boolean = true,
    @Json(name = "announce") val announce: Boolean = false
)

data class Peer(
    val info: DeviceInfo,
    val ip: String,
    val lastSeen: Long = System.currentTimeMillis(),
    val isOnline: Boolean = true
)

@JsonClass(generateAdapter = true)
data class FileMetadata(
    @Json(name = "id") val id: String,
    @Json(name = "fileName") val fileName: String,
    @Json(name = "size") val size: Long,
    @Json(name = "fileType") val fileType: String,
    @Json(name = "sha256") val sha256: String? = null,
    @Json(name = "preview") val preview: String? = null
)

@JsonClass(generateAdapter = true)
data class PrepareUploadRequest(
    @Json(name = "info") val info: DeviceInfo,
    @Json(name = "files") val files: Map<String, FileMetadata>
)

@JsonClass(generateAdapter = true)
data class PrepareUploadResponse(
    @Json(name = "sessionId") val sessionId: String,
    @Json(name = "files") val files: Map<String, String>
)

// ─── Transfer State ───────────────────────────────────────────────────────────

enum class TransferStatus {
    PENDING, ACCEPTED, IN_PROGRESS, COMPLETED, FAILED, CANCELLED, INCOMPLETE
}

data class FileTransferState(
    val fileId: String,
    val fileName: String,
    val fileType: String,
    val totalBytes: Long,
    val receivedBytes: Long = 0L,
    val status: TransferStatus = TransferStatus.PENDING,
    val error: String? = null,
    val localPath: String? = null,
    val startedAt: Long = 0L,
    val completedAt: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val checksumVerified: Boolean = false
) {
    val progress: Float get() =
        if (totalBytes > 0) receivedBytes.toFloat() / totalBytes.toFloat() else 0f
    val progressPercent: Int get() = (progress * 100).toInt()
    val isComplete: Boolean get() = receivedBytes >= totalBytes && totalBytes > 0
    val elapsedMs: Long get() =
        if (startedAt > 0 && completedAt > 0) completedAt - startedAt
        else if (startedAt > 0) System.currentTimeMillis() - startedAt
        else 0L
    val etaSeconds: Long get() =
        if (speedBytesPerSec > 0 && totalBytes > receivedBytes)
            (totalBytes - receivedBytes) / speedBytesPerSec
        else 0L
}

data class TransferSession(
    val sessionId: String,
    val senderId: String,
    val senderAlias: String,
    val senderIp: String,
    val files: Map<String, FileTransferState>,
    val startedAt: Long = System.currentTimeMillis(),
    val overallStatus: TransferStatus = TransferStatus.PENDING
) {
    val totalBytes: Long get() = files.values.sumOf { it.totalBytes }
    val receivedBytes: Long get() = files.values.sumOf { it.receivedBytes }
    val progress: Float get() = if (totalBytes > 0) receivedBytes.toFloat() / totalBytes.toFloat() else 0f
    val progressPercent: Int get() = (progress * 100).toInt()
    val fileCount: Int get() = files.size
    val completedCount: Int get() = files.values.count { it.status == TransferStatus.COMPLETED }
    val allComplete: Boolean get() = completedCount == fileCount && fileCount > 0
}

// ─── Room Database Entities ───────────────────────────────────────────────────

@Entity(tableName = "received_files")
data class ReceivedFileEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val senderAlias: String,
    val fileName: String,
    val fileType: String,
    val totalBytes: Long,
    val receivedBytes: Long,
    val localPath: String?,
    val status: String,
    val receivedAt: Long = System.currentTimeMillis(),
    val checksumVerified: Boolean = false,
    val errorMessage: String? = null
) {
    val transferStatus: TransferStatus get() = try {
        TransferStatus.valueOf(status)
    } catch (e: IllegalArgumentException) {
        TransferStatus.FAILED
    }
    val isTrulyComplete: Boolean get() =
        status == TransferStatus.COMPLETED.name && receivedBytes >= totalBytes && totalBytes > 0
}

@Entity(tableName = "device_history")
data class DeviceHistoryEntity(
    @PrimaryKey val fingerprint: String,
    val alias: String,
    val deviceModel: String?,
    val deviceType: String,
    val ip: String,
    val port: Int,
    val protocol: String,
    val lastSeen: Long = System.currentTimeMillis(),
    val isTrusted: Boolean = false
)

// ─── File Manager Models ──────────────────────────────────────────────────────

enum class FileCategory { ALL, VIDEO, IMAGE, AUDIO, DOCUMENT, APK, OTHER }

data class FileItem(
    val name: String,
    val path: String,
    val size: Long,
    val mimeType: String,
    val isDirectory: Boolean,
    val lastModified: Long,
    val thumbnailPath: String? = null,
    val isIncomplete: Boolean = false
) {
    val displaySize: String get() = formatBytes(size)
    val category: FileCategory get() = when {
        isDirectory -> FileCategory.OTHER
        mimeType.startsWith("video/") -> FileCategory.VIDEO
        mimeType.startsWith("image/") -> FileCategory.IMAGE
        mimeType.startsWith("audio/") -> FileCategory.AUDIO
        mimeType.contains("pdf") || mimeType.contains("text") -> FileCategory.DOCUMENT
        name.endsWith(".apk") -> FileCategory.APK
        else -> FileCategory.OTHER
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    bytes < 1024 * 1024 * 1024 -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
    else -> "${"%.2f".format(bytes / (1024.0 * 1024.0 * 1024.0))} GB"
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000; val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

// ─── UI State ─────────────────────────────────────────────────────────────────

sealed class UiState<out T> {
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String, val retryable: Boolean = true) : UiState<Nothing>()
    object Empty : UiState<Nothing>()
}

sealed class NetworkState {
    object Scanning : NetworkState()
    data class Discovered(val peers: List<Peer>) : NetworkState()
    object NoNetwork : NetworkState()
    data class Error(val message: String) : NetworkState()
}
