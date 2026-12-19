package com.crazylabs.localsendplus.data.model

/** Direction of a transfer, used to label UI and notifications. */
enum class TransferDirection { RECEIVING, SENDING }

enum class TransferStatus {
    PENDING,      // awaiting user confirmation (receive) or peer response (send)
    IN_PROGRESS,
    COMPLETED,
    INCOMPLETE,   // connection closed before all bytes arrived
    FAILED,
    CANCELLED,
}

/** Work that can continue after the byte stream itself has reached 100%. */
enum class TransferStage { TRANSFERRING, FINALIZING, VERIFYING, PUBLISHING, WAITING_FOR_RECEIVER }

/** Per-file progress, kept cheap: plain immutable data, recomputed on change. */
data class FileTransferState(
    val fileId: String,
    val fileName: String,
    val fileType: String,
    val totalBytes: Long,
    val receivedBytes: Long = 0L,
    val status: TransferStatus = TransferStatus.PENDING,
    val localPath: String? = null,
    val checksumVerified: Boolean = false,
    val checksumPresent: Boolean = false,
    val error: String? = null,
) {
    val progress: Float
        get() = if (totalBytes > 0) receivedBytes.toFloat() / totalBytes.toFloat() else 0f
    val progressPercent: Int get() = (progress * 100).toInt()
}

/** A single transfer session (one peer, one or more files). */
data class TransferSession(
    val sessionId: String,
    val direction: TransferDirection,
    val peerAlias: String,
    val peerIp: String,
    val files: Map<String, FileTransferState>,
    val startedAt: Long = System.currentTimeMillis(),
    val status: TransferStatus = TransferStatus.PENDING,
    val stage: TransferStage = TransferStage.TRANSFERRING,
    val stageProgress: Float = 0f,
    val speedBytesPerSecond: Long = 0L,
    val availableStorageBytes: Long? = null,
    val checksumSkipped: Boolean = false,
) {
    val totalBytes: Long get() = files.values.sumOf { it.totalBytes }
    val insufficientStorage: Boolean
        get() = availableStorageBytes != null && totalBytes > availableStorageBytes
    val transferredBytes: Long get() = files.values.sumOf { it.receivedBytes }
    val progressPercent: Int
        get() = if (totalBytes > 0) ((transferredBytes * 100) / totalBytes).toInt() else 0
    val estimatedSecondsRemaining: Long
        get() = if (speedBytesPerSecond > 0) (totalBytes - transferredBytes).coerceAtLeast(0) / speedBytesPerSecond else -1L
    val fileCount: Int get() = files.size
    val hasPendingChecksum: Boolean
        get() = direction == TransferDirection.RECEIVING &&
            !checksumSkipped &&
            (stage == TransferStage.TRANSFERRING ||
                stage == TransferStage.FINALIZING ||
                stage == TransferStage.VERIFYING) &&
            files.values.any {
                it.checksumPresent &&
                    (it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS)
            }
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    bytes < 1024L * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
