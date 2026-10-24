package com.crazylabs.localsendplus.data.transfer

import android.util.Log
import android.webkit.MimeTypeMap
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.data.network.LocalSendClient
import com.crazylabs.localsendplus.data.network.UploadResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the *sending* side: negotiate a session with a peer, then stream each
 * file, reporting progress into a [TransferSession] the UI can render.
 */
class SendManager(
    private val settings: SettingsStore,
    private val client: LocalSendClient,
) {
    companion object {
        private const val TAG = "SendManager"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = ConcurrentHashMap<String, TransferSession>()
    private val cancelled = ConcurrentHashMap<String, AtomicBoolean>()

    private val _sessionFlow = MutableStateFlow<List<TransferSession>>(emptyList())
    val sessionFlow: StateFlow<List<TransferSession>> = _sessionFlow.asStateFlow()

    /**
     * Sends [files] to [peer]. Returns immediately; progress arrives on
     * [sessionFlow]. The local session id is generated here so the UI can
     * cancel before the peer responds.
     */
    fun send(peer: Peer, files: List<File>): String {
        FirebaseEvents.track("send_started", "file_count" to files.size)
        val localId = UUID.randomUUID().toString()
        val cancelFlag = AtomicBoolean(false)
        cancelled[localId] = cancelFlag
        remotePeerPorts[localId] = peer.info.port

        val initialFiles = files.mapIndexed { index, file ->
            val id = index.toString()
            FileTransferState(
                fileId = id,
                fileName = file.name,
                fileType = mimeOf(file),
                totalBytes = 0L,
                localPath = file.absolutePath,
                status = TransferStatus.PENDING,
            )
        }.associateBy { it.fileId }

        val initial = TransferSession(
            sessionId = localId,
            direction = TransferDirection.SENDING,
            peerAlias = peer.info.alias,
            peerIp = peer.ip,
            files = initialFiles,
            status = TransferStatus.PENDING,
        )
        sessions[localId] = initial
        publish()

        scope.launch {
            try {
            // File metadata and sizes touch the filesystem; build them here,
            // on the IO dispatcher, rather than in the caller (the UI thread).
            val metadata = withContext(Dispatchers.IO) {
                val resolved = LinkedHashMap<String, FileMetadata>()
                files.forEachIndexed { index, file ->
                    val id = index.toString()
                    resolved[id] = FileMetadata(
                        id = id,
                        fileName = file.name,
                        size = file.length(),
                        fileType = mimeOf(file),
                    )
                }
                resolved
            }
            update(localId) { session ->
                session.copy(
                    files = session.files.mapValues { (id, state) ->
                        state.copy(totalBytes = metadata[id]?.size ?: state.totalBytes)
                    },
                )
            }
            files.forEachIndexed { index, file ->
                val advertisedSize = metadata[index.toString()]?.size ?: 0L
                if (!file.exists() || !file.isFile || !file.canRead() || file.length() != advertisedSize) {
                    throw IllegalStateException("Source file is unavailable or changed: ${file.name}")
                }
            }
            val request = PrepareUploadRequest(info = settings.deviceInfo(), files = metadata)
            val response = client.prepareUpload(peer.ip, peer.info.port, request)
            if (response == null) {
                FirebaseEvents.track("send_finished", "status" to "failed", "file_count" to files.size)
                update(localId) { it.copy(status = TransferStatus.FAILED) }
                markAllFiles(localId, TransferStatus.FAILED)
                return@launch
            }

            setRemoteSession(localId, response.sessionId)
            update(localId) { it.copy(status = TransferStatus.IN_PROGRESS) }

            var allOk = true
            for ((fileId, file) in files.mapIndexed { i, f -> i.toString() to f }) {
                if (cancelFlag.get()) break
                val fileMetadata = metadata[fileId]
                val token = response.files[fileId]
                if (token == null || fileMetadata == null) {
                    setFile(localId, fileId, TransferStatus.FAILED, "Upload permission or session token unavailable")
                    allOk = false
                    break
                }
                if (!file.exists() || !file.isFile || !file.canRead() || file.length() != fileMetadata.size) {
                    setFile(localId, fileId, TransferStatus.FAILED, "Source file was removed or changed")
                    allOk = false
                    break
                }
                setFile(localId, fileId, TransferStatus.IN_PROGRESS)
                update(localId) { it.copy(stage = TransferStage.TRANSFERRING, stageProgress = 0f) }
                val result = client.uploadFile(
                    ip = peer.ip,
                    port = peer.info.port,
                    sessionId = response.sessionId,
                    fileId = fileId,
                    token = token,
                    file = file,
                    mimeType = mimeOf(file),
                ) { sent, total ->
                    setFileProgress(localId, fileId, sent, total)
                    if (total > 0 && sent >= total) {
                        update(localId) { it.copy(stage = TransferStage.WAITING_FOR_RECEIVER) }
                    }
                }
                if (cancelFlag.get()) {
                    setFile(localId, fileId, TransferStatus.CANCELLED, "Canceled")
                } else {
                    val ok = result == UploadResult.SUCCESS
                    setFile(localId, fileId, if (ok) TransferStatus.COMPLETED else TransferStatus.FAILED,
                        when (result) {
                            UploadResult.SUCCESS -> null
                            UploadResult.SOURCE_CHANGED -> "Source file was removed or changed during transfer"
                            UploadResult.REMOTE_FAILURE -> "The receiver could not save or verify this file"
                        })
                    if (!ok) {
                        allOk = false
                        break
                    }
                }
            }

            if ((!allOk || cancelFlag.get()) && remoteSession[localId] != null) {
                client.cancel(peer.ip, peer.info.port, remoteSession.getValue(localId))
            }

            val finalStatus = when {
                cancelFlag.get() -> TransferStatus.CANCELLED
                allOk -> TransferStatus.COMPLETED
                else -> TransferStatus.FAILED
            }
            update(localId) { it.copy(status = finalStatus, stage = TransferStage.TRANSFERRING) }
            FirebaseEvents.track("send_finished", "status" to finalStatus.name.lowercase(), "file_count" to files.size)
            Log.i(TAG, "send $localId finished: $finalStatus")
            } catch (error: Exception) {
                FirebaseDiagnostics.recordException(error)
                update(localId) { it.copy(status = TransferStatus.FAILED) }
                markAllFiles(localId, TransferStatus.FAILED, error.message ?: "Transfer failed")
                FirebaseEvents.track("send_finished", "status" to "failed", "file_count" to files.size)
                Log.e(TAG, "send failed unexpectedly", error)
            } finally {
                cancelled.remove(localId)
                remoteSession.remove(localId)
                remotePeerPorts.remove(localId)
                progressSamples.keys.removeIf { it.startsWith("$localId:") }
            }
        }

        return localId
    }

    fun cancel(localId: String) {
        FirebaseEvents.track("send_cancelled")
        cancelled[localId]?.set(true)
        val remoteId = remoteSession[localId]
        val session = sessions[localId]
        if (remoteId != null && session != null) {
            scope.launch {
                client.cancel(
                    session.peerIp,
                    remotePeerPorts[localId] ?: com.crazylabs.localsendplus.data.model.DeviceInfo.DEFAULT_PORT,
                    remoteId,
                )
            }
        }
        update(localId) { session ->
            session.copy(
                status = TransferStatus.CANCELLED,
                files = session.files.mapValues { (_, file) ->
                    if (file.status == TransferStatus.PENDING || file.status == TransferStatus.IN_PROGRESS) {
                        file.copy(status = TransferStatus.CANCELLED, error = "Canceled")
                    } else file
                },
            )
        }
    }

    fun cancelAll() {
        sessions.values
            .filter { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }
            .map { it.sessionId }
            .forEach(::cancel)
    }

    fun clearFinished() {
        sessions.entries.removeIf { it.value.status != TransferStatus.IN_PROGRESS && it.value.status != TransferStatus.PENDING }
        publish()
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private inline fun update(id: String, transform: (TransferSession) -> TransferSession) {
        val session = sessions[id] ?: return
        sessions[id] = transform(session)
        publish()
    }

    private fun setRemoteSession(id: String, remoteSessionId: String) {
        // Local id is kept for UI correlation; the remote id is used per upload.
        remoteSession[id] = remoteSessionId
    }

    private val remoteSession = ConcurrentHashMap<String, String>()
    private val remotePeerPorts = ConcurrentHashMap<String, Int>()
    private val progressSamples = ConcurrentHashMap<String, Pair<Long, Long>>()

    private fun setFile(id: String, fileId: String, status: TransferStatus, error: String? = null) {
        update(id) { session ->
            val file = session.files[fileId] ?: return@update session
            session.copy(files = session.files + (fileId to file.copy(
                status = status,
                error = error,
                receivedBytes = if (status == TransferStatus.COMPLETED) file.totalBytes else file.receivedBytes,
            )))
        }
    }

    private fun setFileProgress(id: String, fileId: String, sent: Long, total: Long) {
        val key = "$id:$fileId"
        val now = System.currentTimeMillis()
        val previous = progressSamples.put(key, sent to now)
        val speed = previous?.let { (bytes, time) ->
            val elapsed = now - time
            if (elapsed > 0L && sent >= bytes) ((sent - bytes) * 1_000L) / elapsed else 0L
        } ?: 0L
        update(id) { session ->
            val file = session.files[fileId] ?: return@update session
            session.copy(
                files = session.files + (fileId to file.copy(receivedBytes = sent, totalBytes = total)),
                speedBytesPerSecond = speed,
            )
        }
    }

    private fun markAllFiles(id: String, status: TransferStatus, error: String? = null) {
        update(id) { session ->
            session.copy(files = session.files.mapValues { (_, file) ->
                if (file.status == TransferStatus.PENDING || file.status == TransferStatus.IN_PROGRESS) {
                    file.copy(status = status, error = error)
                } else file
            })
        }
    }

    private fun publish() {
        val finished = sessions.values
            .filter { it.status != TransferStatus.IN_PROGRESS && it.status != TransferStatus.PENDING }
            .sortedByDescending { it.startedAt }
        val keep = finished.take(20).mapTo(HashSet()) { it.sessionId }
        sessions.entries.removeIf { (id, session) ->
            session.status != TransferStatus.IN_PROGRESS && session.status != TransferStatus.PENDING && id !in keep
        }
        _sessionFlow.value = sessions.values.sortedByDescending { it.startedAt }
    }

    private fun mimeOf(file: File): String {
        val ext = file.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}
