package com.localsend.tv.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.localsend.tv.data.db.LocalSendDatabase
import com.localsend.tv.data.model.*
import com.localsend.tv.data.network.DiscoveryManager
import com.localsend.tv.data.network.EmbeddedHttpServer
import com.localsend.tv.util.DeviceIdentityManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalSendRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val discoveryManager: DiscoveryManager,
    private val embeddedServer: EmbeddedHttpServer,
    private val database: LocalSendDatabase,
    private val identityManager: DeviceIdentityManager
) {
    companion object { private const val TAG = "LocalSendRepository" }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ── Peers ──────────────────────────────────────────────────────────────────
    private val _peers = MutableStateFlow<Map<String, Peer>>(emptyMap())
    val peers: StateFlow<Map<String, Peer>> = _peers.asStateFlow()

    // ── Active transfers ───────────────────────────────────────────────────────
    private val _activeSessions = MutableStateFlow<Map<String, TransferSession>>(emptyMap())
    val activeSessions: StateFlow<Map<String, TransferSession>> = _activeSessions.asStateFlow()

    // ── Incoming request (needs user confirmation) ─────────────────────────────
    private val _incomingRequest = MutableSharedFlow<TransferSession>(replay = 1)
    val incomingRequest: SharedFlow<TransferSession> = _incomingRequest

    init {
        setupDiscovery()
        setupServer()
    }

    private fun setupDiscovery() {
        scope.launch {
            discoveryManager.peerFlow.collect { peer ->
                // Don't add ourselves
                if (peer.info.fingerprint == identityManager.fingerprint) return@collect
                val updated = _peers.value.toMutableMap()
                updated[peer.info.fingerprint] = peer
                _peers.value = updated
                // Save to device history
                database.deviceHistoryDao().upsert(
                    DeviceHistoryEntity(
                        fingerprint = peer.info.fingerprint,
                        alias = peer.info.alias,
                        deviceModel = peer.info.deviceModel,
                        deviceType = peer.info.deviceType,
                        ip = peer.ip,
                        port = peer.info.port,
                        protocol = peer.info.protocol,
                        lastSeen = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun setupServer() {
        embeddedServer.getDeviceInfo = { identityManager.deviceInfo }

        embeddedServer.onPrepareUpload = { sessionId, senderInfo, files ->
            // Create pending session
            val fileStates = files.mapValues { (id, meta) ->
                FileTransferState(
                    fileId = id,
                    fileName = meta.fileName,
                    fileType = meta.fileType,
                    totalBytes = meta.size,
                    status = TransferStatus.PENDING
                )
            }
            val session = TransferSession(
                sessionId = sessionId,
                senderId = senderInfo.fingerprint,
                senderAlias = senderInfo.alias,
                senderIp = "",
                files = fileStates,
                overallStatus = TransferStatus.PENDING
            )
            updateSession(session)

            // Notify UI to show accept/reject dialog
            scope.launch { _incomingRequest.emit(session) }
            true // Accept at protocol level; user can still reject via UI (cancel)
        }

        embeddedServer.onFileProgress = { sessionId, fileId, received, total, speed ->
            updateFileState(sessionId, fileId) {
                it.copy(
                    receivedBytes = received,
                    totalBytes = total,
                    speedBytesPerSec = speed,
                    status = TransferStatus.IN_PROGRESS,
                    startedAt = if (it.startedAt == 0L) System.currentTimeMillis() else it.startedAt
                )
            }
        }

        embeddedServer.onFileComplete = { sessionId, fileId, path, verified ->
            updateFileState(sessionId, fileId) {
                it.copy(
                    status = TransferStatus.COMPLETED,
                    localPath = path,
                    completedAt = System.currentTimeMillis(),
                    checksumVerified = verified,
                    receivedBytes = it.totalBytes  // Ensure 100%
                )
            }
            persistFile(sessionId, fileId, path, TransferStatus.COMPLETED, null)
        }

        embeddedServer.onFileIncomplete = { sessionId, fileId, received, total, path ->
            Log.w(TAG, "INCOMPLETE FILE: $fileId $received/$total bytes at $path")
            updateFileState(sessionId, fileId) {
                it.copy(
                    status = TransferStatus.INCOMPLETE,
                    receivedBytes = received,
                    totalBytes = total,
                    localPath = path,
                    completedAt = System.currentTimeMillis(),
                    error = "Transfer incomplete: received ${formatBytes(received)} of ${formatBytes(total)}"
                )
            }
            persistFile(sessionId, fileId, path, TransferStatus.INCOMPLETE,
                "Only $received/$total bytes received - file may be corrupted")
        }

        embeddedServer.onTransferCancelled = { sessionId ->
            val session = _activeSessions.value[sessionId]
            session?.files?.forEach { (fileId, state) ->
                if (state.status == TransferStatus.IN_PROGRESS || state.status == TransferStatus.PENDING) {
                    updateFileState(sessionId, fileId) { it.copy(status = TransferStatus.CANCELLED) }
                }
            }
            updateSessionStatus(sessionId, TransferStatus.CANCELLED)
        }
    }

    fun startListening() {
        discoveryManager.acquireMulticastLock()
        scope.launch { discoveryManager.startListening() }
        embeddedServer.start()
    }

    fun stopListening() {
        discoveryManager.stopListening()
        discoveryManager.releaseMulticastLock()
        embeddedServer.stop()
    }

    suspend fun announce() {
        discoveryManager.announce(identityManager.deviceInfo)
    }

    suspend fun scanSubnet(): List<Peer> {
        val localIp = identityManager.localIp ?: return emptyList()
        val results = discoveryManager.scanSubnet(localIp, localIp)
        results.forEach { (ip, info) ->
            if (info.fingerprint != identityManager.fingerprint) {
                val peer = Peer(info, ip)
                val updated = _peers.value.toMutableMap()
                updated[info.fingerprint] = peer
                _peers.value = updated
            }
        }
        return _peers.value.values.toList()
    }

    fun acceptIncoming(sessionId: String) {
        embeddedServer.acceptSession(sessionId)
        updateSessionStatus(sessionId, TransferStatus.ACCEPTED)
    }

    fun rejectIncoming(sessionId: String) {
        embeddedServer.rejectSession(sessionId)
        updateSessionStatus(sessionId, TransferStatus.CANCELLED)
    }

    fun cancelSession(sessionId: String) {
        embeddedServer.rejectSession(sessionId)
        updateSessionStatus(sessionId, TransferStatus.CANCELLED)
    }

    fun getReceivedFiles() = database.receivedFilesDao().getAllFiles()

    fun getIncompleteFiles() = database.receivedFilesDao().getIncompleteFiles()

    private fun updateSession(session: TransferSession) {
        val updated = _activeSessions.value.toMutableMap()
        updated[session.sessionId] = session
        _activeSessions.value = updated
    }

    private fun updateFileState(sessionId: String, fileId: String, transform: (FileTransferState) -> FileTransferState) {
        val sessions = _activeSessions.value.toMutableMap()
        val session = sessions[sessionId] ?: return
        val files = session.files.toMutableMap()
        val state = files[fileId] ?: return
        files[fileId] = transform(state)

        // Recalculate overall status
        val allCompleted = files.values.all { it.status == TransferStatus.COMPLETED }
        val anyFailed = files.values.any { it.status == TransferStatus.FAILED || it.status == TransferStatus.INCOMPLETE }
        val overallStatus = when {
            allCompleted -> TransferStatus.COMPLETED
            anyFailed && files.values.none { it.status == TransferStatus.IN_PROGRESS } -> TransferStatus.FAILED
            else -> session.overallStatus
        }
        sessions[sessionId] = session.copy(files = files, overallStatus = overallStatus)
        _activeSessions.value = sessions
    }

    private fun updateSessionStatus(sessionId: String, status: TransferStatus) {
        val sessions = _activeSessions.value.toMutableMap()
        val session = sessions[sessionId] ?: return
        sessions[sessionId] = session.copy(overallStatus = status)
        _activeSessions.value = sessions
    }

    private fun persistFile(sessionId: String, fileId: String, path: String?, status: TransferStatus, error: String?) {
        val session = _activeSessions.value[sessionId] ?: return
        val fileState = session.files[fileId] ?: return
        scope.launch {
            database.receivedFilesDao().insert(
                ReceivedFileEntity(
                    id = fileId,
                    sessionId = sessionId,
                    senderAlias = session.senderAlias,
                    fileName = fileState.fileName,
                    fileType = fileState.fileType,
                    totalBytes = fileState.totalBytes,
                    receivedBytes = fileState.receivedBytes,
                    localPath = path,
                    status = status.name,
                    errorMessage = error
                )
            )
        }
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
