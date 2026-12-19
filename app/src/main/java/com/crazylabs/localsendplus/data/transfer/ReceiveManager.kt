package com.crazylabs.localsendplus.data.transfer

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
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

class ReceiveManager(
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
    private val skipPublishSessionIds = ConcurrentHashMap.newKeySet<String>()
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
    override fun saveDirectory(): File = settings.saveDirectory.apply { mkdirs() }
    override fun onPeerRegistered(peer: DeviceInfo, remoteIp: String) = onPeerRegisteredCallback(peer, remoteIp)

    override fun onPrepareUpload(sessionId: String, sender: DeviceInfo, files: Map<String, FileMetadata>, remoteIp: String): Boolean {
        FirebaseEvents.track("receive_requested", "file_count" to files.size)
        val neededBytes = files.values.sumOf { it.size.coerceAtLeast(0L) }
        val availableBytes = availableStorageBytes(saveDirectory())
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
        sessions[sessionId] = session
        publish()

        if (settings.autoAccept) {
            if (availableBytes != null && neededBytes > availableBytes) {
                FirebaseEvents.track("receive_decision", "decision" to "rejected", "reason" to "insufficient_storage")
                val errMsg = context.getString(R.string.incoming_insufficient_storage, formatBytes(neededBytes), formatBytes(availableBytes))
                val failedSession = session.copy(
                    status = TransferStatus.FAILED,
                    files = fileStates.mapValues { (_, f) -> f.copy(status = TransferStatus.FAILED, error = errMsg) },
                )
                finishSession(failedSession, TransferStatus.FAILED)
                NotificationHelper.showFailureNotification(context, files.values.firstOrNull()?.fileName ?: sender.alias, "insufficient_storage")
                return false
            }
            FirebaseEvents.track("receive_decision", "decision" to "auto_accepted")
            markInProgress(sessionId); return true
        }
        if (!settings.notifyIncoming) {
            FirebaseEvents.track("receive_decision", "decision" to "rejected", "reason" to "notifications_disabled")
            rollback(sessionId); return false
        }

        val decision = CompletableDeferred<Boolean>()
        pendingApproval[sessionId] = decision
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
        markInProgress(sessionId)
        FirebaseEvents.track("receive_decision", "decision" to "approved")
        return true
    }

    override fun onUploadProgress(sessionId: String, fileId: String, received: Long, total: Long, speedBps: Long) {
        if (isSessionCancelled(sessionId)) return
        updateFile(sessionId, fileId) { it.copy(receivedBytes = received, status = TransferStatus.IN_PROGRESS) }
        val session = sessions[sessionId] ?: return
        val updated = session.copy(speedBytesPerSecond = speedBps.coerceAtLeast(0L))
        sessions[sessionId] = updated
        publish()
        val aggregateTransferred = updated.transferredBytes
        val aggregateTotal = updated.totalBytes
        NotificationHelper.showProgressNotification(
            context, updated.peerAlias,
            if (aggregateTotal > 0) ((aggregateTransferred * 100) / aggregateTotal).toInt().coerceIn(0, 100) else 0,
            formatBytes(aggregateTransferred), formatBytes(aggregateTotal), sessionId, NotificationHelper.NOTIF_ID_PROGRESS_BASE,
        )
    }

    override fun onUploadComplete(sessionId: String, fileId: String, localPath: String, verified: Boolean) {
        if (isSessionCancelled(sessionId)) {
            deleteFileAsync(localPath)
            return
        }
        val fileBeforeSave = sessions[sessionId]?.files?.get(fileId) ?: return
        if (!verified) {
            val rejectedFile = File(localPath)
            val removed = !rejectedFile.exists() || rejectedFile.delete()
            updateFile(sessionId, fileId) {
                it.copy(status = TransferStatus.FAILED, localPath = if (removed) null else localPath, checksumVerified = false, error = if (removed) "checksum_mismatch" else "checksum_mismatch_delete_failed")
            }
            NotificationHelper.showFailureNotification(context, fileBeforeSave.fileName, "checksum_mismatch")
            finishIfSettled(sessionId)
            return
        }
        if (isSessionCancelled(sessionId) || !sessions.containsKey(sessionId)) {
            deleteFileAsync(localPath)
            return
        }
        var sharedCopySaved = true
        val received = File(localPath)
        val inAppPrivate = isInAppPrivateStorage(received)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && inAppPrivate && settings.publishSharedCopy) {
            updateStage(sessionId, TransferStage.PUBLISHING, 0f)
            val published = publishToSharedMediaStore(
                context, received, fileBeforeSave.fileType, fileBeforeSave.fileName,
                shouldCancel = {
                    isSessionCancelled(sessionId) ||
                        !sessions.containsKey(sessionId) ||
                        sessionId in skipPublishSessionIds
                },
            ) { copied, total -> updateStage(sessionId, TransferStage.PUBLISHING, if (total > 0L) copied.toFloat() / total else 1f) }
            val skippedByUser = sessionId in skipPublishSessionIds && !isSessionCancelled(sessionId)
            skipPublishSessionIds.remove(sessionId)
            sharedCopySaved = published || skippedByUser
        } else if (!inAppPrivate) {
            // Already in shared storage: let gallery/player apps index it in place.
            MediaScannerConnection.scanFile(context, arrayOf(localPath), null, null)
        }
        if (isSessionCancelled(sessionId)) {
            deleteFileAsync(localPath)
            return
        }
        val wasVerified = fileBeforeSave.checksumPresent && !shouldSkipChecksum(sessionId)
        updateFile(sessionId, fileId) {
            it.copy(receivedBytes = it.totalBytes, status = TransferStatus.COMPLETED, localPath = localPath, checksumVerified = wasVerified, error = if (sharedCopySaved) null else "shared_copy_failed")
        }
        if (!sharedCopySaved) NotificationHelper.showFailureNotification(context, fileBeforeSave.fileName, "shared_copy_failed")
        finishIfSettled(sessionId)
    }

    override fun onUploadStage(sessionId: String, stage: TransferStage) = updateStage(sessionId, stage, 0f)
    override fun onUploadVerificationProgress(sessionId: String, checkedBytes: Long, totalBytes: Long) =
        updateStage(sessionId, TransferStage.VERIFYING, if (totalBytes > 0) (checkedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 1f)

    override fun onUploadIncomplete(sessionId: String, fileId: String, received: Long, total: Long, localPath: String?) {
        if (isSessionCancelled(sessionId)) {
            if (localPath != null) deleteFileAsync(localPath)
            return
        }
        updateFile(sessionId, fileId) { it.copy(receivedBytes = received, status = TransferStatus.INCOMPLETE, localPath = localPath) }
        val session = sessions[sessionId] ?: return
        if (settings.notifyIncomplete) {
            NotificationHelper.showIncompleteNotification(context, session.files[fileId]?.fileName ?: "file", NotificationHelper.NOTIF_ID_RESULT_BASE + 1)
        }
        finishIfSettled(sessionId)
    }

    override fun onUploadFailed(sessionId: String, fileId: String, error: String, recoverablePath: String?) {
        if (isSessionCancelled(sessionId)) {
            if (recoverablePath != null) deleteFileAsync(recoverablePath)
            return
        }
        updateFile(sessionId, fileId) { it.copy(status = TransferStatus.FAILED, localPath = recoverablePath, error = error) }
        sessions[sessionId]?.files?.get(fileId)?.fileName?.let { NotificationHelper.showFailureNotification(context, it, error) }
        finishIfSettled(sessionId)
    }

    override fun onSessionCancelled(sessionId: String) {
        cancelledSessionIds.add(sessionId)
        skipChecksumSessionIds.remove(sessionId)
        skipPublishSessionIds.remove(sessionId)
        pendingApproval[sessionId]?.complete(false)
        sessions[sessionId]?.let {
            deleteIncompleteFiles(it)
            finishSession(markSessionCancelled(it), TransferStatus.CANCELLED)
        }
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_INCOMING_BASE)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_RESULT_BASE + 1)
        if (sessions.values.none { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PENDING }) {
            NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        }
        publish()
    }

    fun approve(sessionId: String) { FirebaseEvents.track("receive_decision", "decision" to "accepted"); pendingApproval[sessionId]?.complete(true) }
    fun reject(sessionId: String) { FirebaseEvents.track("receive_decision", "decision" to "rejected"); pendingApproval[sessionId]?.complete(false) }

    fun skipChecksum(sessionId: String) {
        if (sessionId.isBlank()) return
        FirebaseEvents.track("checksum_skipped")
        skipChecksumSessionIds.add(sessionId)
        serverControl?.skipSessionChecksum(sessionId)
        val session = sessions[sessionId] ?: return
        sessions[sessionId] = session.copy(
            checksumSkipped = true,
            stage = if (session.stage == TransferStage.VERIFYING) TransferStage.FINALIZING else session.stage,
        )
        publish()
    }

    /** Stops copying a just-received file into shared storage; the private copy is kept. */
    fun skipPublish(sessionId: String) {
        if (sessionId.isBlank()) return
        skipPublishSessionIds.add(sessionId)
    }

    fun cancel(sessionId: String) {
        if (sessionId.isBlank()) return
        FirebaseEvents.track("receive_cancelled")
        cancelledSessionIds.add(sessionId)
        skipChecksumSessionIds.remove(sessionId)
        skipPublishSessionIds.remove(sessionId)
        pendingApproval[sessionId]?.complete(false)
        serverControl?.cancelSession(sessionId)
        sessions[sessionId]?.let {
            deleteIncompleteFiles(it)
            finishSession(markSessionCancelled(it), TransferStatus.CANCELLED)
        }
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_INCOMING_BASE)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_RESULT_BASE + 1)
        publish()
    }

    fun activeCount(): Int = sessions.values.count { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }

    fun cancelAll() {
        sessions.values
            .filter { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }
            .map { it.sessionId }
            .forEach(::cancel)
    }

    private inline fun updateFile(sessionId: String, fileId: String, transform: (FileTransferState) -> FileTransferState) {
        val session = sessions[sessionId] ?: return
        val file = session.files[fileId] ?: return
        sessions[sessionId] = session.copy(files = session.files + (fileId to transform(file)))
        publish()
    }

    private fun markInProgress(sessionId: String) {
        val session = sessions[sessionId] ?: return
        val files = session.files.mapValues { (_, f) -> if (f.status == TransferStatus.PENDING) f.copy(status = TransferStatus.IN_PROGRESS) else f }
        sessions[sessionId] = session.copy(files = files, status = TransferStatus.IN_PROGRESS)
        publish()
    }

    private fun finishSession(session: TransferSession, status: TransferStatus) {
        sessions[session.sessionId] = session.copy(status = status)
        publish()
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        if (status == TransferStatus.COMPLETED && settings.notifyComplete) {
            NotificationHelper.showCompleteNotification(context, session.peerAlias, session.fileCount, NotificationHelper.NOTIF_ID_RESULT_BASE)
        }
        Log.i(TAG, "session ${session.sessionId} finished: $status")
    }

    private fun finishIfSettled(sessionId: String) {
        val session = sessions[sessionId] ?: return
        if (session.files.values.any { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }) return
        val result = when {
            session.files.values.all { it.status == TransferStatus.COMPLETED } -> TransferStatus.COMPLETED
            session.files.values.any { it.status == TransferStatus.INCOMPLETE } -> TransferStatus.INCOMPLETE
            else -> TransferStatus.FAILED
        }
        FirebaseEvents.track("receive_finished", "status" to result.name.lowercase(), "file_count" to session.fileCount)
        finishSession(session, result)
    }

    private fun updateStage(sessionId: String, stage: TransferStage, progress: Float) {
        val session = sessions[sessionId] ?: return
        sessions[sessionId] = session.copy(stage = stage, stageProgress = progress.coerceIn(0f, 1f))
        publish()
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
        sessions.remove(sessionId); pendingApproval.remove(sessionId); skipChecksumSessionIds.remove(sessionId); skipPublishSessionIds.remove(sessionId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_INCOMING_BASE)
        publish()
    }

    private fun publish() {
        val keep = sessions.values.filter { it.status != TransferStatus.IN_PROGRESS && it.status != TransferStatus.PENDING }
            .sortedByDescending { it.startedAt }.take(20).mapTo(HashSet()) { it.sessionId }
        sessions.entries.removeIf { (id, s) ->
            val remove = s.status != TransferStatus.IN_PROGRESS && s.status != TransferStatus.PENDING && id !in keep
            if (remove) {
                cancelledSessionIds.remove(id)
                skipChecksumSessionIds.remove(id)
                skipPublishSessionIds.remove(id)
            }
            remove
        }
        _sessionFlow.value = sessions.values.sortedByDescending { it.startedAt }
    }
}
