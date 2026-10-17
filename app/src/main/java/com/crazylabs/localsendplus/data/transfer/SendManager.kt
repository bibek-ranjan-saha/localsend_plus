package com.crazylabs.localsendplus.data.transfer

import android.util.Log
import android.webkit.MimeTypeMap
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.network.LocalSendClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
        val localId = UUID.randomUUID().toString()
        val cancelFlag = AtomicBoolean(false)
        cancelled[localId] = cancelFlag

        val metadata = LinkedHashMap<String, FileMetadata>()
        files.forEachIndexed { index, file ->
            val id = index.toString()
            metadata[id] = FileMetadata(
                id = id,
                fileName = file.name,
                size = file.length(),
                fileType = mimeOf(file),
            )
        }

        val initial = TransferSession(
            sessionId = localId,
            direction = TransferDirection.SENDING,
            peerAlias = peer.info.alias,
            peerIp = peer.ip,
            files = metadata.mapValues { (id, meta) ->
                FileTransferState(id, meta.fileName, meta.fileType, meta.size, status = TransferStatus.PENDING)
            },
            status = TransferStatus.PENDING,
        )
        sessions[localId] = initial
        publish()

        scope.launch {
            val request = PrepareUploadRequest(info = settings.deviceInfo(), files = metadata)
            val response = client.prepareUpload(peer.ip, peer.info.port, request)
            if (response == null) {
                update(localId) { it.copy(status = TransferStatus.FAILED) }
                markAllFiles(localId, TransferStatus.FAILED)
                return@launch
            }

            setRemoteSession(localId, response.sessionId)
            update(localId) { it.copy(status = TransferStatus.IN_PROGRESS) }

            var allOk = true
            for ((fileId, file) in files.mapIndexed { i, f -> i.toString() to f }) {
                if (cancelFlag.get()) break
                val token = response.files[fileId]
                if (token == null) {
                    setFile(localId, fileId, TransferStatus.FAILED)
                    allOk = false
                    continue
                }
                setFile(localId, fileId, TransferStatus.IN_PROGRESS)
                val ok = client.uploadFile(
                    ip = peer.ip,
                    port = peer.info.port,
                    sessionId = response.sessionId,
                    fileId = fileId,
                    token = token,
                    file = file,
                    mimeType = mimeOf(file),
                ) { sent, total ->
                    setFileProgress(localId, fileId, sent, total)
                }
                setFile(localId, fileId, if (ok) TransferStatus.COMPLETED else TransferStatus.FAILED)
                if (!ok) allOk = false
            }

            val finalStatus = when {
                cancelFlag.get() -> TransferStatus.CANCELLED
                allOk -> TransferStatus.COMPLETED
                else -> TransferStatus.FAILED
            }
            update(localId) { it.copy(status = finalStatus) }
            cancelled.remove(localId)
            Log.i(TAG, "send $localId finished: $finalStatus")
        }

        return localId
    }

    fun cancel(localId: String) {
        cancelled[localId]?.set(true)
        val remoteId = remoteSession[localId]
        val session = sessions[localId]
        if (remoteId != null && session != null) {
            scope.launch {
                client.cancel(session.peerIp, com.crazylabs.localsendplus.data.model.DeviceInfo.DEFAULT_PORT, remoteId)
            }
        }
        update(localId) { it.copy(status = TransferStatus.CANCELLED) }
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

    private fun setFile(id: String, fileId: String, status: TransferStatus) {
        update(id) { session ->
            val file = session.files[fileId] ?: return@update session
            session.copy(files = session.files + (fileId to file.copy(
                status = status,
                receivedBytes = if (status == TransferStatus.COMPLETED) file.totalBytes else file.receivedBytes,
            )))
        }
    }

    private fun setFileProgress(id: String, fileId: String, sent: Long, total: Long) {
        update(id) { session ->
            val file = session.files[fileId] ?: return@update session
            session.copy(files = session.files + (fileId to file.copy(receivedBytes = sent, totalBytes = total)))
        }
    }

    private fun markAllFiles(id: String, status: TransferStatus) {
        update(id) { session ->
            session.copy(files = session.files.mapValues { (_, f) -> f.copy(status = status) })
        }
    }

    private fun publish() {
        _sessionFlow.value = sessions.values.sortedByDescending { it.startedAt }
    }

    private fun mimeOf(file: File): String {
        val ext = file.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}
