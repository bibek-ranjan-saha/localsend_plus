package com.crazylabs.localsendplus.data.network

import android.util.Log
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.files.SharedDownload
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.PrepareUploadResponse
import com.crazylabs.localsendplus.data.model.TransferStage
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal interface LocalSendServerHandler {
    fun deviceInfo(): DeviceInfo
    fun saveDirectory(): File
    fun createSharedDownload(displayName: String, mimeType: String): SharedDownload? = null
    fun skipChecksumVerification(): Boolean
    fun shouldSkipChecksum(sessionId: String): Boolean = skipChecksumVerification()
    fun isSessionCancelled(sessionId: String): Boolean = false
    fun onPrepareUpload(sessionId: String, sender: DeviceInfo, files: Map<String, FileMetadata>, remoteIp: String): Boolean
    fun onPeerRegistered(peer: DeviceInfo, remoteIp: String) = Unit
    fun onUploadProgress(sessionId: String, fileId: String, received: Long, total: Long, speedBps: Long)
    fun onUploadStage(sessionId: String, stage: TransferStage)
    fun onUploadVerificationProgress(sessionId: String, checkedBytes: Long, totalBytes: Long)
    fun onUploadComplete(sessionId: String, fileId: String, localPath: String)
    fun onUploadIncomplete(sessionId: String, fileId: String, received: Long, total: Long, localPath: String?)
    fun onUploadFailed(sessionId: String, fileId: String, error: String, recoverablePath: String?)
    fun onSessionCancelled(sessionId: String)
}

internal class LocalSendHttpServer(
    private val moshi: Moshi,
    private val handler: LocalSendServerHandler,
    private val port: Int = DeviceInfo.DEFAULT_PORT,
) {
    companion object {
        private const val TAG = "LocalSendHttpServer"
        private const val CHUNK_SIZE = 256 * 1024
        private const val SOCKET_BUFFER_SIZE = 512 * 1024
        private const val MAX_SESSIONS = 16
        private const val MAX_PENDING_APPROVALS = 4
        private const val MAX_FILES_PER_SESSION = 500
        private const val SESSION_TTL_MS = 10 * 60_000L
        private const val MAX_UNDECLARED_UPLOAD_BYTES = 100L * 1024 * 1024
    }

    @Volatile private var serverSocket: ServerSocket? = null
    private val deviceAdapter = moshi.adapter(DeviceInfo::class.java)
    private val mapAdapter = moshi.adapter<Map<String, String>>(Types.newParameterizedType(Map::class.java, String::class.java, String::class.java))
    private val pool = ThreadPoolExecutor(4, 24, 30L, TimeUnit.SECONDS, SynchronousQueue()) { r -> Thread(r, "ls-http").apply { isDaemon = true } }
    private val approvalSlots = Semaphore(MAX_PENDING_APPROVALS)

    private val sessions = ConcurrentHashMap<String, MutableMap<String, String>>()
    private val sessionFiles = ConcurrentHashMap<String, Map<String, FileMetadata>>()
    private val sessionCreatedAt = ConcurrentHashMap<String, Long>()
    private val activeClients = ConcurrentHashMap.newKeySet<Socket>()
    private val cancelledSessions = ConcurrentHashMap.newKeySet<String>()
    private val skipChecksumSessions = ConcurrentHashMap.newKeySet<String>()
    private val activeUploads = ConcurrentHashMap<String, MutableSet<Socket>>()
    private val destinationLock = Any()

    @Synchronized
    fun start() {
        if (serverSocket != null) return
        val listener = runCatching { ServerSocket() }.getOrElse { error ->
            Log.e(TAG, "could not create the receive socket", error)
            return
        }
        try {
            listener.reuseAddress = true
            listener.receiveBufferSize = SOCKET_BUFFER_SIZE
            listener.bind(InetSocketAddress(port))
        } catch (error: IOException) {
            runCatching { listener.close() }
            Log.e(TAG, "could not listen on port $port", error)
            return
        }
        serverSocket = listener
        Thread({
            try {
                Log.i(TAG, "HTTP server listening on port ${listener.localPort}")
                while (serverSocket === listener) {
                    val client = listener.accept()
                    activeClients += client
                    if (serverSocket !== listener) {
                        activeClients.remove(client)
                        client.close()
                        break
                    }
                    try {
                        pool.execute {
                            try {
                                handleConnection(client)
                            } finally {
                                activeClients.remove(client)
                            }
                        }
                    } catch (error: java.util.concurrent.RejectedExecutionException) {
                        activeClients.remove(client)
                        runCatching { respondJson(client.getOutputStream(), 503, """{"message":"Server busy"}""") }
                        runCatching { client.close() }
                    }
                }
            } catch (error: IOException) {
                if (serverSocket === listener) Log.e(TAG, "accept failed", error)
            } finally {
                runCatching { listener.close() }
                synchronized(this) {
                    if (serverSocket === listener) serverSocket = null
                }
            }
        }, "ls-http-accept").apply { isDaemon = true }.start()
    }

    @Synchronized
    fun stop() {
        val listener = serverSocket
        serverSocket = null
        runCatching { listener?.close() }
        cancelledSessions.addAll(activeUploads.keys)
        activeClients.forEach { runCatching { it.close() } }; activeClients.clear()
        sessions.keys.toList().forEach { handler.onSessionCancelled(it) }
        sessions.clear(); sessionFiles.clear(); sessionCreatedAt.clear()
        activeUploads.clear(); cancelledSessions.clear(); skipChecksumSessions.clear()
    }

    /** Gracefully stops all active uploads for [sessionId] and marks it so temp files are deleted. */
    fun cancelSession(sessionId: String) {
        if (sessionId.isBlank()) return
        cancelledSessions.add(sessionId)
        activeUploads[sessionId]?.toList()?.forEach { runCatching { it.close() } }
        if (activeUploads[sessionId].isNullOrEmpty()) cancelledSessions.remove(sessionId)
        sessions.remove(sessionId)
        sessionFiles.remove(sessionId)
        sessionCreatedAt.remove(sessionId)
        skipChecksumSessions.remove(sessionId)
    }

    /** Skips checksum calculation/verification for an active receive session. */
    fun skipSessionChecksum(sessionId: String) {
        if (sessionId.isNotBlank()) skipChecksumSessions.add(sessionId)
    }

    private fun handleConnection(client: Socket) {
        try {
            client.soTimeout = 30_000
            client.tcpNoDelay = true
            runCatching { client.receiveBufferSize = SOCKET_BUFFER_SIZE }
            val input = BufferedInputStream(client.getInputStream(), CHUNK_SIZE)
            val out = client.getOutputStream()
            val head = readHead(input) ?: return respondJson(out, 400, """{"message":"Bad Request"}""")

            val infoJson by lazy { deviceAdapter.toJson(handler.deviceInfo()) }
            val isV1 = head.path.startsWith("/api/localsend/v1/")
            val route = head.path.removePrefix("/api/localsend/v2").removePrefix("/api/localsend/v1")
            val ip = client.inetAddress?.hostAddress.orEmpty()
            when {
                head.method == "GET" && route == "/info" -> respondJson(out, 200, infoJson)
                head.method == "POST" && route == "/register" -> {
                    runCatching { deviceAdapter.fromJson(readBodyString(input, head.contentLength)) }.getOrNull()?.let { handler.onPeerRegistered(it, ip) }
                    respondJson(out, 200, infoJson)
                }
                head.method == "POST" && (route == "/prepare-upload" || (isV1 && route == "/send-request")) ->
                    handlePrepareUpload(out, readBodyString(input, head.contentLength), ip, isV1)
                head.method == "POST" && (route == "/upload" || (isV1 && route == "/send")) -> handleUpload(input, out, head, client)
                head.method == "POST" && route == "/cancel" -> {
                    val sessionId = head.query["sessionId"].orEmpty()
                    if (sessionId.isNotBlank() && (sessions.containsKey(sessionId) || activeUploads.containsKey(sessionId))) {
                        cancelSession(sessionId)
                        handler.onSessionCancelled(sessionId)
                    }
                    respondJson(out, 200, "{}")
                }
                else -> respondJson(out, 404, """{"message":"Not Found"}""")
            }
        } catch (e: Exception) {
            Log.e(TAG, "connection error", e)
        } finally {
            runCatching { client.close() }
        }
    }

    private fun handlePrepareUpload(out: OutputStream, body: String, remoteIp: String, isV1: Boolean = false) {
        val cutoff = System.currentTimeMillis() - SESSION_TTL_MS
        sessionCreatedAt.entries.removeIf { (id, createdAt) ->
            val expired = createdAt < cutoff && activeUploads[id].isNullOrEmpty()
            if (expired) { sessions.remove(id); sessionFiles.remove(id) }
            expired
        }
        if (sessions.size >= MAX_SESSIONS) return respondJson(out, 429, """{"message":"Too many active sessions"}""")
        if (!approvalSlots.tryAcquire()) return respondJson(out, 429, """{"message":"Too many pending requests"}""")
        try {
            val request = runCatching { moshi.adapter(PrepareUploadRequest::class.java).fromJson(body) }
                .onFailure { Log.w(TAG, "malformed prepare-upload", it) }.getOrNull()
                ?: return respondJson(out, 400, """{"message":"Invalid JSON"}""")
            if (request.files.isEmpty() || request.files.size > MAX_FILES_PER_SESSION) {
                return respondJson(out, 400, """{"message":"Invalid file count"}""")
            }

            val sessionId = UUID.randomUUID().toString()
            val tokens = ConcurrentHashMap<String, String>()
            request.files.keys.forEach { tokens[it] = UUID.randomUUID().toString() }
            sessions[sessionId] = tokens; sessionFiles[sessionId] = request.files; sessionCreatedAt[sessionId] = System.currentTimeMillis()

            val accepted = try {
                handler.onPrepareUpload(sessionId, request.info, request.files, remoteIp = remoteIp)
            } catch (e: Exception) {
                Log.e(TAG, "onPrepareUpload failed", e); false
            }
            if (!accepted) {
                sessions.remove(sessionId); sessionFiles.remove(sessionId); sessionCreatedAt.remove(sessionId)
                return respondJson(out, 403, """{"message":"Rejected"}""")
            }
            val json = if (isV1) mapAdapter.toJson(tokens) else moshi.adapter(PrepareUploadResponse::class.java).toJson(PrepareUploadResponse(sessionId, tokens))
            respondJson(out, 200, json)
        } finally {
            approvalSlots.release()
        }
    }

    private fun handleUpload(input: InputStream, out: OutputStream, head: Head, client: Socket) {
        val fileId = head.query["fileId"].orEmpty()
        val token = head.query["token"].orEmpty()
        val sessionId = head.query["sessionId"].orEmpty().ifBlank {
            sessions.entries.firstOrNull { (_, map) -> constantTimeEquals(map[fileId], token) }?.key.orEmpty()
        }
        val tokens = sessions[sessionId]
        if (tokens == null || !constantTimeEquals(tokens[fileId], token)) return respondJson(out, 403, """{"message":"Invalid session or token"}""")
        val metadata = sessionFiles[sessionId]?.get(fileId) ?: return respondJson(out, 400, """{"message":"Unknown file"}""")

        val bodyInput: InputStream = if (head.isChunked) ChunkedInputStream(input) else input
        val total = when {
            metadata.size > 0 -> metadata.size
            head.contentLength > 0 -> head.contentLength.coerceAtMost(MAX_UNDECLARED_UPLOAD_BYTES)
            else -> 0L
        }
        activeUploads.computeIfAbsent(sessionId) { ConcurrentHashMap.newKeySet() }.add(client)
        val safeName = sanitiseFileName(metadata.fileName)
        var shared: SharedDownload? = null
        var dir: File? = null
        var tmp: File? = null
        var finalFile: File? = null
        var received = 0L; var lastTime = System.currentTimeMillis(); var lastBytes = 0L; var speed = 0L
        var uploadCommitted = false
        var inputInterrupted = false

        fun isCancelled(): Boolean = sessionId in cancelledSessions || handler.isSessionCancelled(sessionId)
        fun isChecksumSkipped(): Boolean =
            handler.skipChecksumVerification() ||
                sessionId in skipChecksumSessions ||
                handler.shouldSkipChecksum(sessionId)

        var digest: MessageDigest? =
            if (!isChecksumSkipped() && !metadata.sha256.isNullOrEmpty()) MessageDigest.getInstance("SHA-256") else null
        try {
            if (isCancelled()) return
            shared = handler.createSharedDownload(safeName, metadata.fileType)
            val output = shared?.openOutputStream() ?: run {
                val directory = handler.saveDirectory()
                dir = directory
                File.createTempFile(".receive-", ".localsend_tmp", directory).also { tmp = it }
                    .let(::FileOutputStream)
            }
            BufferedOutputStream(output, CHUNK_SIZE).use { fos ->
                val buffer = ByteArray(CHUNK_SIZE)
                while (received < total) {
                    if (isCancelled()) break
                    val toRead = minOf(buffer.size.toLong(), total - received).toInt()
                    val read = try {
                        bodyInput.read(buffer, 0, toRead)
                    } catch (error: IOException) {
                        inputInterrupted = true
                        throw error
                    }
                    if (read == -1) break
                    fos.write(buffer, 0, read)
                    if (digest != null) {
                        if (isChecksumSkipped()) digest = null else digest?.update(buffer, 0, read)
                    }
                    received += read
                    val now = System.currentTimeMillis()
                    if (now - lastTime >= 400) {
                        speed = ((received - lastBytes) * 1000L) / (now - lastTime)
                        lastTime = now; lastBytes = received
                        handler.onUploadProgress(sessionId, fileId, received, total, speed)
                    }
                }
                fos.flush()
            }
            if (isCancelled()) { deleteFileQuietly(tmp); return }
            // Consume the terminal chunk before replying and closing the connection.
            if (head.isChunked && received == total && bodyInput.read() != -1) {
                throw IOException("Upload body exceeds the declared file size")
            }
            handler.onUploadProgress(sessionId, fileId, received, total, speed)

            if (total > 0 && received < total) {
                val savedPath = tmp?.let { moveToUniqueDestination(it, checkNotNull(dir), safeName) ?: it }?.absolutePath
                handler.onUploadIncomplete(sessionId, fileId, received, total, savedPath)
                return respondJson(out, 500, """{"message":"Transfer incomplete"}""")
            }

            if (isCancelled()) { deleteFileQuietly(tmp); return }
            handler.onUploadStage(sessionId, TransferStage.FINALIZING)
            val activeDigest = if (isChecksumSkipped()) null else digest
            val verified = if (activeDigest == null) true else {
                val expected = metadata.sha256.orEmpty().lowercase()
                val actual = activeDigest.digest().joinToString("") { "%02x".format(it) }
                constantTimeEquals(actual, expected)
            }

            if (isCancelled()) {
                deleteFileQuietly(tmp)
                return
            }
            if (!verified) {
                deleteFileQuietly(tmp)
                handler.onUploadFailed(sessionId, fileId, "checksum_mismatch", tmp?.takeIf(File::exists)?.absolutePath)
                return respondJson(out, 422, """{"message":"Checksum verification failed"}""")
            }

            val destination = shared?.commit()
                ?: moveToUniqueDestination(checkNotNull(tmp), checkNotNull(dir), safeName)
                ?: error("Could not finalize uploaded file")
            finalFile = destination
            if (isCancelled()) {
                if (shared == null) deleteFileQuietly(destination)
                return
            }
            handler.onUploadComplete(sessionId, fileId, destination.absolutePath)
            uploadCommitted = true
            respondJson(out, 200, "{}")
        } catch (e: Exception) {
            if (isCancelled()) {
                deleteFileQuietly(tmp)
                if (shared == null) deleteFileQuietly(finalFile)
            } else if (uploadCommitted) {
                Log.w(TAG, "upload response failed after commit for $fileId", e)
            } else {
                Log.e(TAG, "upload failed for $fileId", e); FirebaseDiagnostics.recordException(e)
                if (received in 1 until total && inputInterrupted) {
                    val savedPath = tmp?.let { moveToUniqueDestination(it, checkNotNull(dir), safeName) ?: it }?.absolutePath
                    handler.onUploadIncomplete(sessionId, fileId, received, total, savedPath)
                } else {
                    val recoverable = listOfNotNull(
                        tmp?.takeIf { it.exists() && it.length() > 0L },
                        finalFile?.takeIf { shared == null && it.exists() && it.length() > 0L },
                    ).firstOrNull()
                    if (recoverable == null || recoverable != tmp) deleteFileQuietly(tmp)
                    if (recoverable == null && shared == null) deleteFileQuietly(finalFile)
                    handler.onUploadFailed(sessionId, fileId, e.message ?: "Upload could not be saved", recoverable?.absolutePath)
                }
            }
            if (!isCancelled()) runCatching { respondJson(out, 500, """{"message":"Upload failed"}""") }
        } finally {
            if (!uploadCommitted) shared?.discard()
            activeUploads[sessionId]?.let { uploads ->
                uploads.remove(client)
                if (uploads.isEmpty()) {
                    activeUploads.remove(sessionId, uploads)
                    cancelledSessions.remove(sessionId)
                    skipChecksumSessions.remove(sessionId)
                }
            }
            tokens.remove(fileId)
            if (sessions[sessionId]?.isEmpty() == true) {
                sessions.remove(sessionId); sessionFiles.remove(sessionId); sessionCreatedAt.remove(sessionId)
                cancelledSessions.remove(sessionId); skipChecksumSessions.remove(sessionId)
            }
        }
    }

    private fun deleteFileQuietly(file: File?) {
        if (file != null && file.exists() && !file.delete()) {
            Log.w(TAG, "could not delete temp file: ${file.absolutePath}")
        }
    }

    private fun moveToUniqueDestination(source: File, dir: File, name: String): File? = synchronized(destinationLock) {
        val destination = uniqueDestination(dir, name)
        if (!isInsideDirectory(dir, destination)) return null
        if (source.renameTo(destination)) destination else null
    }
}
