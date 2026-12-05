package com.crazylabs.localsendplus.data.transfer

import android.content.Context
import android.content.ContentValues
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.TransferStage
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
                checksumPresent = !meta.sha256.isNullOrEmpty(),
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
        sessions[sessionId] = session.copy(speedBytesPerSecond = speedBps.coerceAtLeast(0L))
        publish()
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
        val fileBeforeSave = sessions[sessionId]?.files?.get(fileId) ?: return
        if (!verified) {
            val rejectedFile = File(localPath)
            val removed = !rejectedFile.exists() || rejectedFile.delete()
            updateFile(sessionId, fileId) {
                it.copy(
                    status = TransferStatus.FAILED,
                    localPath = if (removed) null else localPath,
                    checksumVerified = false,
                    error = if (removed) "checksum_mismatch" else "checksum_mismatch_delete_failed",
                )
            }
            NotificationHelper.showFailureNotification(context, fileBeforeSave.fileName, "checksum_mismatch")
            finishIfSettled(sessionId)
            return
        }
        if (!sessions.containsKey(sessionId)) return
        var sharedCopySaved = true
        val received = File(localPath)
        // A second full copy is only needed when the file sits in the app's
        // private folder, other apps should see it, and the OS has scoped
        // storage. A file already in shared storage just needs indexing.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            isInAppPrivateStorage(received) && settings.publishSharedCopy
        ) {
            val size = received.length()
            updateStage(sessionId, TransferStage.PUBLISHING, 0f, 0L, size)
            sharedCopySaved = publishToSharedMedia(
                received, fileBeforeSave.fileType, fileBeforeSave.fileName,
                shouldCancel = { !sessions.containsKey(sessionId) },
            ) { copied, total ->
                updateStage(sessionId, TransferStage.PUBLISHING,
                    if (total > 0L) copied.toFloat() / total else 1f, copied, total)
            }
        } else if (!isInAppPrivateStorage(received)) {
            // Shared storage: let gallery/player apps index it in place.
            MediaScannerConnection.scanFile(context, arrayOf(localPath), null, null)
        }
        updateFile(sessionId, fileId) {
            it.copy(
                receivedBytes = it.totalBytes,
                status = TransferStatus.COMPLETED,
                localPath = localPath,
                checksumVerified = fileBeforeSave.checksumPresent,
                error = if (sharedCopySaved) null else "shared_copy_failed",
            )
        }
        if (!sharedCopySaved) {
            NotificationHelper.showFailureNotification(context, fileBeforeSave.fileName, "shared_copy_failed")
        }
        finishIfSettled(sessionId)
    }

    override fun onUploadStage(sessionId: String, stage: TransferStage) {
        updateStage(sessionId, stage, 0f)
    }

    override fun onUploadVerificationProgress(sessionId: String, checkedBytes: Long, totalBytes: Long) {
        updateStage(
            sessionId,
            TransferStage.VERIFYING,
            if (totalBytes > 0) (checkedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 1f,
            checkedBytes,
            totalBytes,
        )
    }

    override fun shouldVerifyChecksum(): Boolean = !settings.skipVerification

    /** True for the app-specific folders other apps can't read (Android/data/<pkg>, internal). */
    private fun isInAppPrivateStorage(file: File): Boolean {
        val path = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val privateRoots = buildList {
            add(context.filesDir)
            add(context.cacheDir)
            context.getExternalFilesDirs(null).filterNotNull().forEach { add(it.parentFile ?: it) }
        }
        return privateRoots.any { root ->
            val rootPath = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
            path == rootPath || path.startsWith(rootPath + File.separator)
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
        finishIfSettled(sessionId)
    }

    override fun onUploadFailed(sessionId: String, fileId: String, error: String, recoverablePath: String?) {
        updateFile(sessionId, fileId) {
            it.copy(status = TransferStatus.FAILED, localPath = recoverablePath, error = error)
        }
        sessions[sessionId]?.files?.get(fileId)?.fileName?.let {
            NotificationHelper.showFailureNotification(context, it, error)
        }
        finishIfSettled(sessionId)
    }

    override fun onSessionCancelled(sessionId: String) {
        sessions[sessionId]?.let {
            deleteIncompleteFiles(it)
            finishSession(it, TransferStatus.CANCELLED)
        }
        sessions.remove(sessionId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_RESULT_BASE + 1)
        if (sessions.values.none { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PENDING }) {
            NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        }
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
        sessions[sessionId]?.let {
            deleteIncompleteFiles(it)
            finishSession(it, TransferStatus.CANCELLED)
        }
        sessions.remove(sessionId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_RESULT_BASE + 1)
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
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
        if (status == TransferStatus.COMPLETED && settings.notifyComplete) {
            NotificationHelper.showCompleteNotification(
                context = context,
                senderAlias = session.peerAlias,
                fileCount = session.fileCount,
                notifId = NotificationHelper.NOTIF_ID_RESULT_BASE,
            )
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

    private fun updateStage(
        sessionId: String,
        stage: TransferStage,
        progress: Float,
        bytesDone: Long = 0L,
        bytesTotal: Long = 0L,
    ) {
        val session = sessions[sessionId] ?: return
        sessions[sessionId] = session.copy(
            stage = stage,
            stageProgress = progress.coerceIn(0f, 1f),
            stageBytesDone = bytesDone,
            stageBytesTotal = bytesTotal,
        )
        publish()
    }

    private fun deleteIncompleteFiles(session: TransferSession) {
        session.files.values
            .filter { it.status == TransferStatus.INCOMPLETE }
            .mapNotNull { it.localPath }
            .forEach { path ->
                val file = File(path)
                if (file.exists() && !file.delete()) Log.w(TAG, "could not remove cancelled partial file: $path")
            }
    }

    /** Copy a private received file into shared media storage for external players. */
    private fun publishToSharedMedia(
        source: File,
        mimeType: String,
        displayName: String,
        shouldCancel: () -> Boolean,
        onProgress: (Long, Long) -> Unit,
    ): Boolean {
        val (collection, relativePath) = when {
            mimeType.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/LocalSend"
            mimeType.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/LocalSend"
            mimeType.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/LocalSend"
            else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/LocalSend"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val total = source.length()
        var uri: Uri? = null
        return try {
            uri = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(uri, "w")?.use { output ->
                source.inputStream().use { input ->
                    // MediaStore writes go through FUSE on Android 11+; each
                    // write is a round trip, so big chunks are much faster.
                    val buffer = ByteArray(1024 * 1024)
                    var copied = 0L
                    var lastReport = System.currentTimeMillis()
                    var count: Int
                    while (input.read(buffer).also { count = it } != -1) {
                        if (shouldCancel()) error("Transfer cancelled")
                        output.write(buffer, 0, count)
                        copied += count
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 200L) {
                            onProgress(copied, total)
                            lastReport = now
                        }
                    }
                    onProgress(copied, total)
                }
            } ?: error("Could not open shared media destination")
            if (shouldCancel()) error("Transfer cancelled")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            true
        } catch (error: Exception) {
            Log.w(TAG, "could not publish playable media copy", error)
            uri?.let { runCatching { resolver.delete(it, null, null) } }
            false
        }
    }

    private fun rollback(sessionId: String) {
        sessions.remove(sessionId)
        pendingApproval.remove(sessionId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_INCOMING_BASE)
        publish()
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
}
