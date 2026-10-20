package com.crazylabs.localsendplus.data.transfer

import android.content.Context
import android.util.Log
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.data.network.LocalSendServerHandler
import com.crazylabs.localsendplus.notification.NotificationHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns the *receive* side of a transfer: it is the [LocalSendServerHandler]
 * the HTTP server delegates to.
 *
 * Flow for an incoming transfer:
 *  1. `prepare-upload` arrives -> create a session.
 *  2. If auto-accept is on we accept immediately; otherwise we post a
 *     notification with Accept/Reject and block that one server thread until
 *     the user decides (or 60 s elapse).
 *  3. Files stream in; progress updates mutate the session state.
 *  4. On completion the session is closed and a result notification is shown.
 *
 * The UI observes [sessions]; nothing here holds large buffers between calls.
 */
class ReceiveManager(
    private val context: Context,
    private val settings: SettingsStore,
) : LocalSendServerHandler {

    companion object {
        private const val TAG = "ReceiveManager"
        private const val APPROVAL_TIMEOUT_MS = 60_000L
    }

    private val sessions = ConcurrentHashMap<String, TransferSession>()
    private val pendingApproval = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val _sessionFlow = MutableStateFlow<List<TransferSession>>(emptyList())
    val sessionFlow: StateFlow<List<TransferSession>> = _sessionFlow.asStateFlow()

    // ── LocalSendServerHandler ────────────────────────────────────────────────

    override fun deviceInfo(): DeviceInfo = settings.deviceInfo()

    override fun saveDirectory(): File = settings.saveDirectory.apply { mkdirs() }

    override fun onPrepareUpload(
        sessionId: String,
        sender: DeviceInfo,
        files: Map<String, FileMetadata>,
        remoteIp: String,
    ): Boolean {
        FirebaseEvents.track("receive_requested", "file_count" to files.size)
        val fileStates = files.mapValues { (id, meta) ->
            FileTransferState(
                fileId = id,
                fileName = meta.fileName,
                fileType = meta.fileType,
                totalBytes = meta.size,
            )
        }
        sessions[sessionId] = TransferSession(
            sessionId = sessionId,
            direction = TransferDirection.RECEIVING,
            peerAlias = sender.alias,
            peerIp = remoteIp,
            files = fileStates,
            status = TransferStatus.PENDING,
        )
        publish()

        if (settings.autoAccept) {
            FirebaseEvents.track("receive_decision", "decision" to "auto_accepted")
            markInProgress(sessionId)
            return true
        }

        if (!settings.notifyIncoming) {
            FirebaseEvents.track("receive_decision", "decision" to "rejected", "reason" to "notifications_disabled")
            // No notification and no auto-accept means nobody can approve: reject.
            rollback(sessionId)
            return false
        }

        val decision = CompletableDeferred<Boolean>()
        pendingApproval[sessionId] = decision
        val notifId = NotificationHelper.NOTIF_ID_INCOMING_BASE
        val totalSize = files.values.sumOf { it.size }
        NotificationHelper.showIncomingNotification(
            context = context,
            sessionId = sessionId,
            senderAlias = sender.alias,
            fileDescription = "${files.size} file(s) · ${formatBytes(totalSize)}",
            notifId = notifId,
        )

        val approved = try {
            runBlocking { withTimeoutOrNull(APPROVAL_TIMEOUT_MS) { decision.await() } } ?: false
        } finally {
            pendingApproval.remove(sessionId)
            NotificationHelper.cancel(context, notifId)
        }

        if (!approved) {
            FirebaseEvents.track("receive_decision", "decision" to "not_approved")
            rollback(sessionId)
            return false
        }
        markInProgress(sessionId)
        FirebaseEvents.track("receive_decision", "decision" to "approved")
        return true
    }

    override fun onUploadProgress(
        sessionId: String,
        fileId: String,
        received: Long,
        total: Long,
        speedBps: Long,
    ) {
        updateFile(sessionId, fileId) { it.copy(receivedBytes = received, status = TransferStatus.IN_PROGRESS) }
        val session = sessions[sessionId] ?: return
        if (session.fileCount == 1) {
            NotificationHelper.showProgressNotification(
                context = context,
                senderAlias = session.peerAlias,
                progressPercent = if (total > 0) ((received * 100) / total).toInt() else 0,
                receivedBytes = formatBytes(received),
                totalBytes = formatBytes(total),
                sessionId = sessionId,
                notifId = NotificationHelper.NOTIF_ID_PROGRESS_BASE,
            )
        }
    }

    override fun onUploadComplete(
        sessionId: String,
        fileId: String,
        localPath: String,
        verified: Boolean,
    ) {
        updateFile(sessionId, fileId) {
            it.copy(
                receivedBytes = it.totalBytes,
                status = TransferStatus.COMPLETED,
                localPath = localPath,
                checksumVerified = verified,
            )
        }
        val session = sessions[sessionId] ?: return
        val allDone = session.files.values.all { it.status == TransferStatus.COMPLETED }
        if (allDone) {
            FirebaseEvents.track("receive_finished", "status" to "completed", "file_count" to session.fileCount)
            finishSession(session, TransferStatus.COMPLETED)
        }
    }

    override fun onUploadIncomplete(
        sessionId: String,
        fileId: String,
        received: Long,
        total: Long,
        localPath: String?,
    ) {
        updateFile(sessionId, fileId) {
            it.copy(
                receivedBytes = received,
                status = TransferStatus.INCOMPLETE,
                localPath = localPath,
            )
        }
        val session = sessions[sessionId] ?: return
        if (settings.notifyIncomplete) {
            NotificationHelper.showIncompleteNotification(
                context,
                session.files[fileId]?.fileName ?: "file",
                NotificationHelper.NOTIF_ID_RESULT_BASE + 1,
            )
        }
        if (session.files.values.none { it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS }) {
            FirebaseEvents.track("receive_finished", "status" to "incomplete", "file_count" to session.fileCount)
            finishSession(session, TransferStatus.INCOMPLETE)
        }
    }

    override fun onSessionCancelled(sessionId: String) {
        sessions[sessionId]?.let { finishSession(it, TransferStatus.CANCELLED) }
        sessions.remove(sessionId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        publish()
    }

    // ── User actions (from notification buttons / UI) ─────────────────────────

    fun approve(sessionId: String) {
        FirebaseEvents.track("receive_decision", "decision" to "accepted")
        pendingApproval[sessionId]?.complete(true)
    }

    fun reject(sessionId: String) {
        FirebaseEvents.track("receive_decision", "decision" to "rejected")
        pendingApproval[sessionId]?.complete(false)
    }

    fun cancel(sessionId: String) {
        FirebaseEvents.track("receive_cancelled")
        sessions[sessionId]?.let { finishSession(it, TransferStatus.CANCELLED) }
        sessions.remove(sessionId)
        publish()
    }

    /** True while a transfer is active — used by the Quick Settings tile. */
    fun activeCount(): Int = sessions.values.count {
        it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private inline fun updateFile(
        sessionId: String,
        fileId: String,
        transform: (FileTransferState) -> FileTransferState,
    ) {
        val session = sessions[sessionId] ?: return
        val file = session.files[fileId] ?: return
        val updatedFiles = session.files + (fileId to transform(file))
        sessions[sessionId] = session.copy(files = updatedFiles)
        publish()
    }

    private fun markInProgress(sessionId: String) {
        val session = sessions[sessionId] ?: return
        val files = session.files.mapValues { (_, f) ->
            if (f.status == TransferStatus.PENDING) f.copy(status = TransferStatus.IN_PROGRESS) else f
        }
        sessions[sessionId] = session.copy(files = files, status = TransferStatus.IN_PROGRESS)
        publish()
    }

    private fun finishSession(session: TransferSession, status: TransferStatus) {
        sessions[session.sessionId] = session.copy(status = status)
        publish()
        if (status == TransferStatus.COMPLETED && settings.notifyComplete) {
            NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
            NotificationHelper.showCompleteNotification(
                context = context,
                senderAlias = session.peerAlias,
                fileCount = session.fileCount,
                notifId = NotificationHelper.NOTIF_ID_RESULT_BASE,
            )
        }
        Log.i(TAG, "session ${session.sessionId} finished: $status")
    }

    private fun rollback(sessionId: String) {
        sessions.remove(sessionId)
        pendingApproval.remove(sessionId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_INCOMING_BASE)
        publish()
    }

    private fun publish() {
        _sessionFlow.value = sessions.values.sortedByDescending { it.startedAt }
    }
}
