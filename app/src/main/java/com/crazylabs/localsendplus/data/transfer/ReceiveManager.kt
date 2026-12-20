package com.crazylabs.localsendplus.data.transfer

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.data.network.LocalSendHttpServer
import com.crazylabs.localsendplus.data.network.LocalSendServerHandler
import com.crazylabs.localsendplus.notification.NotificationHelper
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

internal class ReceiveManager(
    private val context: Context,
    private val settings: SettingsStore,
    private val onPeerRegisteredCallback: (DeviceInfo, String) -> Unit = { _, _ -> },
) : LocalSendServerHandler {

    companion object {
        private const val TAG = "ReceiveManager"
        private const val APPROVAL_TIMEOUT_MS = 60_000L
    }

    private val sessions = ConcurrentHashMap<String, TransferSession>()
    private val pendingApproval = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val cancelledSessionIds = ConcurrentHashMap.newKeySet<String>()
    private val skipChecksumSessionIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var serverControl: LocalSendHttpServer? = null
    private val _sessionFlow = MutableStateFlow<List<TransferSession>>(emptyList())
    val sessionFlow: StateFlow<List<TransferSession>> = _sessionFlow.asStateFlow()

    internal fun attachServer(server: LocalSendHttpServer) {
        serverControl = server
    }

    override fun deviceInfo(): DeviceInfo = settings.deviceInfo()
    override fun skipChecksumVerification(): Boolean = settings.skipChecksumVerification
    override fun shouldSkipChecksum(sessionId: String): Boolean =
        settings.skipChecksumVerification || sessionId in skipChecksumSessionIds
    override fun isSessionCancelled(sessionId: String): Boolean = sessionId in cancelledSessionIds
    override fun saveDirectory(): File = settings.prepareSaveDirectory()
    override fun createSharedDownload(displayName: String, mimeType: String) =
        settings.createSharedDownload(displayName, mimeType)
    override fun onPeerRegistered(peer: DeviceInfo, remoteIp: String) = onPeerRegisteredCallback(peer, remoteIp)

    override fun onPrepareUpload(sessionId: String, sender: DeviceInfo, files: Map<String, FileMetadata>, remoteIp: String): Boolean {
        FirebaseEvents.track("receive_requested", "file_count" to files.size)
        val autoAccept = settings.autoAccept
        if (!autoAccept && !settings.notifyIncoming) {
            FirebaseEvents.track("receive_decision", "decision" to "rejected", "reason" to "notifications_disabled")
            return false
        }
        val neededBytes = files.values.sumOf { it.size.coerceAtLeast(0L) }
        val volume = if (settings.receivesThroughMediaStore) Environment.getExternalStorageDirectory() else saveDirectory()
        val availableBytes = availableStorageBytes(volume)
        val fileStates = files.mapValues { (id, meta) ->
            FileTransferState(id, meta.fileName, meta.fileType, meta.size, checksumPresent = !meta.sha256.isNullOrEmpty())
        }
        val session = TransferSession(
            sessionId = sessionId,
            direction = TransferDirection.RECEIVING,
            peerAlias = sender.alias,
            peerIp = remoteIp,
            files = fileStates,
            status = TransferStatus.PENDING,
            availableStorageBytes = availableBytes,
            checksumSkipped = settings.skipChecksumVerification,
        )
        val decision = if (autoAccept) null else CompletableDeferred<Boolean>().also { pendingApproval[sessionId] = it }
        sessions[sessionId] = session
        publish()

        if (decision == null) {
            if (availableBytes != null && neededBytes > availableBytes) {
                FirebaseEvents.track("receive_decision", "decision" to "rejected", "reason" to "insufficient_storage")
                val errMsg = context.getString(R.string.incoming_insufficient_storage, formatBytes(neededBytes), formatBytes(availableBytes))
                val failedSession = session.copy(
                    status = TransferStatus.FAILED,
                    files = fileStates.mapValues { (_, f) -> f.copy(status = TransferStatus.FAILED, error = errMsg) },
                )
                if (updateActiveSession(sessionId) { failedSession } != null) {
                    onSessionFinished(failedSession)
                    NotificationHelper.showFailureNotification(context, files.values.firstOrNull()?.fileName ?: sender.alias, "insufficient_storage")
                }
                return false
            }
            FirebaseEvents.track("receive_decision", "decision" to "auto_accepted")
            return markInProgress(sessionId)
        }
        val notifId = NotificationHelper.NOTIF_ID_INCOMING_BASE
        val description = if (availableBytes != null && neededBytes > availableBytes) {
            context.getString(R.string.notif_incoming_low_space, formatBytes(neededBytes), formatBytes(availableBytes), files.size)
        } else {
            "${files.size} file(s) · ${formatBytes(neededBytes)}"
        }
        NotificationHelper.showIncomingNotification(context, sessionId, sender.alias, description, notifId)

        val approved = try {
            runBlocking { withTimeoutOrNull(APPROVAL_TIMEOUT_MS) { decision.await() } } ?: false
        } finally {
            pendingApproval.remove(sessionId)
            NotificationHelper.cancel(context, notifId)
        }
        if (!approved || isSessionCancelled(sessionId)) {
            FirebaseEvents.track("receive_decision", "decision" to "not_approved")
            rollback(sessionId); return false
        }
        if (!markInProgress(sessionId)) return false
        FirebaseEvents.track("receive_decision", "decision" to "approved")
        return true
    }

    override fun onUploadProgress(sessionId: String, fileId: String, received: Long, total: Long, speedBps: Long) {
        val updated = updateFile(sessionId, fileId, speedBps) {
            it.copy(receivedBytes = received, status = TransferStatus.IN_PROGRESS)
        } ?: return
        if (sessions[sessionId]?.isActive() != true) return
        val aggregateTransferred = updated.transferredBytes
        val aggregateTotal = updated.totalBytes
        NotificationHelper.showProgressNotification(
            context, updated.peerAlias,
            if (aggregateTotal > 0) ((aggregateTransferred * 100) / aggregateTotal).toInt().coerceIn(0, 100) else 0,
            formatBytes(aggregateTransferred), formatBytes(aggregateTotal), sessionId, NotificationHelper.NOTIF_ID_PROGRESS_BASE,
        )
    }

    override fun onUploadComplete(sessionId: String, fileId: String, localPath: String) {
        val wasSkipped = shouldSkipChecksum(sessionId)
        val updated = updateFile(sessionId, fileId) {
            it.copy(
                receivedBytes = it.totalBytes, status = TransferStatus.COMPLETED,
                localPath = localPath, checksumVerified = it.checksumPresent && !wasSkipped,
            )
        }
        if (updated == null) {
            deleteFileAsync(localPath)
            return
        }
        if (!settings.receivesThroughMediaStore && !isInAppPrivateStorage(File(localPath))) {
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(localPath), null, null) }
                .onFailure { Log.w(TAG, "could not index received file", it) }
        }
        finishIfSettled(sessionId)
    }

    override fun onUploadStage(sessionId: String, stage: TransferStage) = updateStage(sessionId, stage, 0f)
    override fun onUploadVerificationProgress(sessionId: String, checkedBytes: Long, totalBytes: Long) =
        updateStage(sessionId, TransferStage.VERIFYING, if (totalBytes > 0) (checkedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 1f)

    override fun onUploadIncomplete(sessionId: String, fileId: String, received: Long, total: Long, localPath: String?) {
        val session = updateFile(sessionId, fileId) {
            it.copy(receivedBytes = received, status = TransferStatus.INCOMPLETE, localPath = localPath)
        }
        if (session == null) {
            localPath?.let(::deleteFileAsync)
            return
        }
        if (settings.notifyIncomplete) {
            NotificationHelper.showIncompleteNotification(context, session.files[fileId]?.fileName ?: "file", NotificationHelper.NOTIF_ID_RESULT_BASE + 1)
        }
        finishIfSettled(sessionId)
    }

    override fun onUploadFailed(sessionId: String, fileId: String, error: String, recoverablePath: String?) {
        val session = updateFile(sessionId, fileId) {
            it.copy(status = TransferStatus.FAILED, localPath = recoverablePath, error = error)
        }
        if (session == null) {
            recoverablePath?.let(::deleteFileAsync)
            return
        }
        session.files[fileId]?.fileName?.let { NotificationHelper.showFailureNotification(context, it, error) }
        finishIfSettled(sessionId)
    }

    override fun onSessionCancelled(sessionId: String) {
        cancelTransferState(sessionId)
        clearCancelledNotifications()
    }

    fun approve(sessionId: String) { FirebaseEvents.track("receive_decision", "decision" to "accepted"); pendingApproval[sessionId]?.complete(true) }
    fun reject(sessionId: String) { FirebaseEvents.track("receive_decision", "decision" to "rejected"); pendingApproval[sessionId]?.complete(false) }

    fun skipChecksum(sessionId: String) {
        if (sessionId.isBlank()) return
        FirebaseEvents.track("checksum_skipped")
        skipChecksumSessionIds.add(sessionId)
        serverControl?.skipSessionChecksum(sessionId)
        updateActiveSession(sessionId) { session ->
            session.copy(
                checksumSkipped = true,
                stage = if (session.stage == TransferStage.VERIFYING) TransferStage.FINALIZING else session.stage,
            )
        }
    }

    fun cancel(sessionId: String) {
        if (sessionId.isBlank()) return
        FirebaseEvents.track("receive_cancelled")
        cancelTransferState(sessionId)
        LocalSendCore.backgroundScope.launch {
            serverControl?.cancelSession(sessionId)
            clearCancelledNotifications()
        }
    }

    private fun cancelTransferState(sessionId: String) {
        cancelledSessionIds.add(sessionId)
        skipChecksumSessionIds.remove(sessionId)
        pendingApproval[sessionId]?.complete(false)
        var cancelled: TransferSession? = null
        sessions.computeIfPresent(sessionId) { _, session ->
            if (session.isActive()) markSessionCancelled(session).also { cancelled = it } else session
        }
        cancelled?.let {
            deleteIncompleteFiles(it)
            publish()
        }
    }

    private fun clearCancelledNotifications() {
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_INCOMING_BASE)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_RESULT_BASE + 1)
        if (sessions.values.none { it.isActive() }) {
            NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        }
    }

    fun activeCount(): Int = sessions.values.count { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }

    fun cancelAll() {
        sessions.values
            .filter { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }
            .map { it.sessionId }
            .forEach(::cancel)
    }

    private fun TransferSession.isActive(): Boolean =
        status == TransferStatus.PENDING || status == TransferStatus.IN_PROGRESS

    private fun updateActiveSession(
        sessionId: String,
        transform: (TransferSession) -> TransferSession?,
    ): TransferSession? {
        var updated: TransferSession? = null
        sessions.computeIfPresent(sessionId) { _, session ->
            if (!session.isActive() || isSessionCancelled(sessionId)) session
            else transform(session)?.also { updated = it } ?: session
        }
        if (updated != null) publish()
        return updated
    }

    private fun updateFile(
        sessionId: String,
        fileId: String,
        speedBps: Long? = null,
        transform: (FileTransferState) -> FileTransferState,
    ): TransferSession? = updateActiveSession(sessionId) { session ->
        val file = session.files[fileId] ?: return@updateActiveSession null
        if (file.status != TransferStatus.PENDING && file.status != TransferStatus.IN_PROGRESS) {
            return@updateActiveSession null
        }
        session.copy(
            files = session.files + (fileId to transform(file)),
            speedBytesPerSecond = speedBps?.coerceAtLeast(0L) ?: session.speedBytesPerSecond,
        )
    }

    private fun markInProgress(sessionId: String): Boolean = updateActiveSession(sessionId) { session ->
        val files = session.files.mapValues { (_, file) ->
            if (file.status == TransferStatus.PENDING) file.copy(status = TransferStatus.IN_PROGRESS) else file
        }
        session.copy(files = files, status = TransferStatus.IN_PROGRESS)
    } != null

    private fun onSessionFinished(session: TransferSession) {
        if (sessions.values.none { it.isActive() }) {
            NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        }
        if (session.status == TransferStatus.COMPLETED && settings.notifyComplete) {
            NotificationHelper.showCompleteNotification(context, session.peerAlias, session.fileCount, NotificationHelper.NOTIF_ID_RESULT_BASE)
        }
        Log.i(TAG, "session ${session.sessionId} finished: ${session.status}")
    }

    private fun finishIfSettled(sessionId: String) {
        val settled = updateActiveSession(sessionId) { session ->
            if (session.files.values.any { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }) {
                return@updateActiveSession null
            }
            val status = when {
                session.files.values.all { it.status == TransferStatus.COMPLETED } -> TransferStatus.COMPLETED
                session.files.values.any { it.status == TransferStatus.INCOMPLETE } -> TransferStatus.INCOMPLETE
                else -> TransferStatus.FAILED
            }
            session.copy(status = status)
        } ?: return
        FirebaseEvents.track("receive_finished", "status" to settled.status.name.lowercase(), "file_count" to settled.fileCount)
        onSessionFinished(settled)
    }

    private fun updateStage(sessionId: String, stage: TransferStage, progress: Float) {
        updateActiveSession(sessionId) { it.copy(stage = stage, stageProgress = progress.coerceIn(0f, 1f)) }
    }

    /** True for app-specific folders (Android/data/<pkg>, internal storage) other apps cannot read. */
    private fun isInAppPrivateStorage(file: File): Boolean {
        val path = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val privateRoots = buildList {
            add(context.filesDir)
            context.cacheDir?.let { add(it) }
            context.getExternalFilesDirs(null).filterNotNull().forEach { add(it.parentFile ?: it) }
        }
        return privateRoots.any { root ->
            val rootPath = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
            path == rootPath || path.startsWith(rootPath + File.separator)
        }
    }

    private fun markSessionCancelled(session: TransferSession): TransferSession = session.copy(
        status = TransferStatus.CANCELLED,
        files = session.files.mapValues { (_, f) ->
            if (f.status == TransferStatus.PENDING || f.status == TransferStatus.IN_PROGRESS) {
                f.copy(status = TransferStatus.CANCELLED)
            } else {
                f
            }
        },
    )

    private fun deleteIncompleteFiles(session: TransferSession) {
        val paths = session.files.values
            .filter { it.status != TransferStatus.COMPLETED }
            .mapNotNull { it.localPath }
        if (paths.isEmpty()) return
        LocalSendCore.backgroundScope.launch(Dispatchers.IO) {
            paths.forEach { path ->
                val file = File(path)
                if (file.exists() && !file.delete()) Log.w(TAG, "could not remove cancelled partial file: $path")
            }
        }
    }

    private fun deleteFileAsync(path: String) {
        LocalSendCore.backgroundScope.launch(Dispatchers.IO) {
            val file = File(path)
            if (file.exists() && !file.delete()) Log.w(TAG, "could not remove cancelled file: $path")
        }
    }

    private fun rollback(sessionId: String) {
        sessions.remove(sessionId); pendingApproval.remove(sessionId); skipChecksumSessionIds.remove(sessionId)
        cancelledSessionIds.remove(sessionId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_INCOMING_BASE)
        publish()
    }

    @Synchronized
    private fun publish() {
        val expired = sessions.values.filterNot { it.isActive() }
            .sortedByDescending { it.startedAt }.drop(20)
        expired.forEach { session ->
            if (sessions.remove(session.sessionId, session)) {
                cancelledSessionIds.remove(session.sessionId)
                skipChecksumSessionIds.remove(session.sessionId)
            }
        }
        _sessionFlow.value = sessions.values.sortedByDescending { it.startedAt }
    }
}
