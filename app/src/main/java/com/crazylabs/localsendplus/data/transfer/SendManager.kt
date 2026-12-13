package com.crazylabs.localsendplus.data.transfer

import android.util.Log
import android.webkit.MimeTypeMap
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.network.LocalSendClient
import com.crazylabs.localsendplus.data.network.UploadResult
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class SendManager(
    private val settings: SettingsStore,
    private val client: LocalSendClient,
) {
    companion object { private const val TAG = "SendManager" }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionsLock = Any()
    private val sessions = ConcurrentHashMap<String, TransferSession>()
    private val cancelled = ConcurrentHashMap<String, AtomicBoolean>()
    private val remoteSession = ConcurrentHashMap<String, String>()
    private val remotePeerPorts = ConcurrentHashMap<String, Int>()
    private val progressSamples = ConcurrentHashMap<String, Pair<Long, Long>>()
    private val _sessionFlow = MutableStateFlow<List<TransferSession>>(emptyList())
    val sessionFlow: StateFlow<List<TransferSession>> = _sessionFlow.asStateFlow()

    fun send(peer: Peer, files: List<File>): String {
        FirebaseEvents.track("send_started", "file_count" to files.size)
        val localId = UUID.randomUUID().toString()
        val cancelFlag = AtomicBoolean(false)
        cancelled[localId] = cancelFlag
        remotePeerPorts[localId] = peer.info.port

        val initialFiles = files.mapIndexed { index, file ->
            val id = index.toString()
            FileTransferState(id, file.name, mimeOf(file), 0L, localPath = file.absolutePath, status = TransferStatus.PENDING)
        }.associateBy { it.fileId }

        sessions[localId] = TransferSession(localId, TransferDirection.SENDING, peer.info.alias, peer.ip, initialFiles, status = TransferStatus.PENDING)
        publish()

        scope.launch {
            try {
                val metadata = withContext(Dispatchers.IO) {
                    LinkedHashMap<String, FileMetadata>().apply {
                        files.forEachIndexed { index, file ->
                            val id = index.toString()
                            put(id, FileMetadata(id, file.name, file.length(), mimeOf(file)))
                        }
                    }
                }
                update(localId) { s ->
                    s.copy(files = s.files.mapValues { (id, st) -> st.copy(totalBytes = metadata[id]?.size ?: st.totalBytes) })
                }
                files.forEachIndexed { index, file ->
                    val size = metadata[index.toString()]?.size ?: 0L
                    if (!file.exists() || !file.isFile || !file.canRead() || file.length() != size) {
                        throw IllegalStateException("Source file is unavailable or changed: ${file.name}")
                    }
                }
                val response = client.prepareUpload(peer.ip, peer.info.port, PrepareUploadRequest(settings.deviceInfo(), metadata))
                if (response == null) {
                    FirebaseEvents.track("send_finished", "status" to "failed", "file_count" to files.size)
                    update(localId) { it.copy(status = TransferStatus.FAILED) }
                    markAllFiles(localId, TransferStatus.FAILED)
                    return@launch
                }

                remoteSession[localId] = response.sessionId
                update(localId) { it.copy(status = TransferStatus.IN_PROGRESS, stage = TransferStage.TRANSFERRING, stageProgress = 0f) }

                val concurrency = if (files.size > 1) 2 else 1
                val gate = Semaphore(concurrency)
                val failed = AtomicBoolean(false)
                coroutineScope {
                    files.mapIndexed { index, file ->
                        async {
                            gate.withPermit {
                                if (cancelFlag.get() || failed.get()) return@withPermit
                                val fileId = index.toString()
                                val fileMetadata = metadata[fileId]
                                val token = response.files[fileId]
                                if (token == null || fileMetadata == null) {
                                    setFile(localId, fileId, TransferStatus.FAILED, "Upload permission or session token unavailable")
                                    failed.set(true); return@withPermit
                                }
                                if (!file.exists() || !file.isFile || !file.canRead() || file.length() != fileMetadata.size) {
                                    setFile(localId, fileId, TransferStatus.FAILED, "Source file was removed or changed")
                                    failed.set(true); return@withPermit
                                }
                                setFile(localId, fileId, TransferStatus.IN_PROGRESS)
                                val result = client.uploadFile(peer.ip, peer.info.port, response.sessionId, fileId, token, file, mimeOf(file)) { sent, total ->
                                    setFileProgress(localId, fileId, sent, total)
                                    if (concurrency == 1 && total > 0 && sent >= total) update(localId) { it.copy(stage = TransferStage.WAITING_FOR_RECEIVER) }
                                }
                                if (cancelFlag.get()) {
                                    setFile(localId, fileId, TransferStatus.CANCELLED, "Canceled")
                                } else {
                                    val ok = result == UploadResult.SUCCESS
                                    val err = when (result) {
                                        UploadResult.SUCCESS -> null
                                        UploadResult.SOURCE_CHANGED -> "Source file was removed or changed during transfer"
                                        UploadResult.REMOTE_FAILURE -> "The receiver could not save or verify this file"
                                    }
                                    setFile(localId, fileId, if (ok) TransferStatus.COMPLETED else TransferStatus.FAILED, err)
                                    if (!ok) failed.set(true)
                                }
                            }
                        }
                    }.awaitAll()
                }
                val allOk = !failed.get() && !cancelFlag.get()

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
            } catch (error: Exception) {
                FirebaseDiagnostics.recordException(error)
                update(localId) { it.copy(status = TransferStatus.FAILED) }
                markAllFiles(localId, TransferStatus.FAILED, error.message ?: "Transfer failed")
                FirebaseEvents.track("send_finished", "status" to "failed", "file_count" to files.size)
                Log.e(TAG, "send failed unexpectedly", error)
            } finally {
                cancelled.remove(localId); remoteSession.remove(localId); remotePeerPorts.remove(localId)
                progressSamples.remove(localId)
            }
        }
        return localId
    }

    fun cancel(localId: String) {
        cancelled[localId]?.set(true)
        val remoteId = remoteSession[localId]
        val session = sessions[localId]
        if (remoteId != null && session != null) {
            scope.launch { client.cancel(session.peerIp, remotePeerPorts[localId] ?: DeviceInfo.DEFAULT_PORT, remoteId) }
        }
        update(localId) { s ->
            s.copy(
                status = TransferStatus.CANCELLED,
                files = s.files.mapValues { (_, f) ->
                    if (f.status == TransferStatus.PENDING || f.status == TransferStatus.IN_PROGRESS) f.copy(status = TransferStatus.CANCELLED, error = "Canceled") else f
                },
            )
        }
    }

    fun cancelAll() {
        sessions.values.filter { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }.map { it.sessionId }.forEach(::cancel)
    }

    fun checkFilesReadable(files: List<File>): String? = checkFilesReadablePreflight(files)
    fun checkSenderStorage(files: List<File>): String? = checkSenderStoragePreflight(files)

    private inline fun update(id: String, transform: (TransferSession) -> TransferSession) {
        synchronized(sessionsLock) {
            val session = sessions[id] ?: return
            sessions[id] = transform(session)
            publish()
        }
    }

    private fun setFile(id: String, fileId: String, status: TransferStatus, error: String? = null) {
        update(id) { s ->
            val file = s.files[fileId] ?: return@update s
            s.copy(files = s.files + (fileId to file.copy(status = status, error = error, receivedBytes = if (status == TransferStatus.COMPLETED) file.totalBytes else file.receivedBytes)))
        }
    }

    private fun setFileProgress(id: String, fileId: String, sent: Long, total: Long) {
        val now = System.currentTimeMillis()
        update(id) { s ->
            val file = s.files[fileId] ?: return@update s
            val updatedFiles = s.files + (fileId to file.copy(receivedBytes = sent, totalBytes = total))
            val aggregateTransferred = updatedFiles.values.sumOf { it.receivedBytes }
            val prev = progressSamples[id]
            val speed = when {
                prev == null -> {
                    progressSamples[id] = aggregateTransferred to now
                    s.speedBytesPerSecond
                }
                now - prev.second >= 350L -> {
                    val dt = now - prev.second
                    progressSamples[id] = aggregateTransferred to now
                    if (aggregateTransferred >= prev.first) ((aggregateTransferred - prev.first) * 1_000L) / dt else s.speedBytesPerSecond
                }
                else -> s.speedBytesPerSecond
            }
            s.copy(files = updatedFiles, speedBytesPerSecond = speed)
        }
    }

    private fun markAllFiles(id: String, status: TransferStatus, error: String? = null) {
        update(id) { s ->
            s.copy(files = s.files.mapValues { (_, f) ->
                if (f.status == TransferStatus.PENDING || f.status == TransferStatus.IN_PROGRESS) f.copy(status = status, error = error) else f
            })
        }
    }

    private fun publish() {
        val keep = sessions.values.filter { it.status != TransferStatus.IN_PROGRESS && it.status != TransferStatus.PENDING }
            .sortedByDescending { it.startedAt }.take(20).mapTo(HashSet()) { it.sessionId }
        sessions.entries.removeIf { (id, s) -> s.status != TransferStatus.IN_PROGRESS && s.status != TransferStatus.PENDING && id !in keep }
        _sessionFlow.value = sessions.values.sortedByDescending { it.startedAt }
    }

    private fun mimeOf(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
}
