package com.crazylabs.localsendplus.data.network

import android.util.Log
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.PrepareUploadResponse
import com.crazylabs.localsendplus.data.model.TransferStage
import com.squareup.moshi.Moshi
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Callbacks the server needs from the transfer layer.
 * Implemented by [com.crazylabs.localsendplus.data.transfer.ReceiveManager].
 */
interface LocalSendServerHandler {
    fun deviceInfo(): DeviceInfo
    fun saveDirectory(): File

    /**
     * Called for every incoming `prepare-upload`. Blocks until the user accepts
     * (or auto-accept is on) and returns whether we should proceed.
     */
    fun onPrepareUpload(
        sessionId: String,
        sender: DeviceInfo,
        files: Map<String, FileMetadata>,
        remoteIp: String,
    ): Boolean

    fun onUploadProgress(sessionId: String, fileId: String, received: Long, total: Long, speedBps: Long)
    fun onUploadStage(sessionId: String, stage: TransferStage)
    fun onUploadVerificationProgress(sessionId: String, checkedBytes: Long, totalBytes: Long)
    fun onUploadComplete(sessionId: String, fileId: String, localPath: String, verified: Boolean)
    fun onUploadIncomplete(sessionId: String, fileId: String, received: Long, total: Long, localPath: String?)
    fun onUploadFailed(sessionId: String, fileId: String, error: String, recoverablePath: String?)
    fun onSessionCancelled(sessionId: String)
    /** False on a trusted network: the sender's checksum is not re-checked. */
    fun shouldVerifyChecksum(): Boolean = true
}

/**
 * Minimal, dependency-free HTTP/1.1 server that speaks the LocalSend v2
 * receive API. Deliberately small: a fixed 4-thread pool, 64 KB transfer
 * buffers, and no connection keep-alive — enough for a LAN receiver while
 * staying friendly to low-RAM TVs.
 *
 * Endpoints:
 *   GET  /api/localsend/v2/info
 *   POST /api/localsend/v2/register
 *   POST /api/localsend/v2/prepare-upload
 *   POST /api/localsend/v2/upload?sessionId=&fileId=&token=
 *   POST /api/localsend/v2/cancel?sessionId=
 *
 * Unlike a naive `BufferedReader` parser, request heads are read byte-by-byte
 * from the same buffered stream that the body is then read from, so no body
 * bytes are ever swallowed (a classic cause of truncated downloads).
 */
class LocalSendHttpServer(
    private val moshi: Moshi,
    private val handler: LocalSendServerHandler,
    private val port: Int = DeviceInfo.DEFAULT_PORT,
) {
    companion object {
        private const val TAG = "LocalSendHttpServer"
        private const val CHUNK_SIZE = 256 * 1024
        private const val MAX_HEAD_BYTES = 64 * 1024
        private const val CRLFCRLF = 0x0D0A0D0A
    }

    private val isRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val pool = (Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "ls-http").apply { isDaemon = true }
    } as ThreadPoolExecutor).apply {
        // Keep transfer workers only while transfers are active; an idle
        // receiver should not pin four worker stacks for the process lifetime.
        setKeepAliveTime(30L, TimeUnit.SECONDS)
        allowCoreThreadTimeOut(true)
    }

    // sessionId -> (fileId -> single-use token)
    private val sessions = ConcurrentHashMap<String, MutableMap<String, String>>()
    private val sessionFiles = ConcurrentHashMap<String, Map<String, FileMetadata>>()
    private val activeClients = ConcurrentHashMap.newKeySet<Socket>()
    private val cancelledSessions = ConcurrentHashMap.newKeySet<String>()
    private val activeUploads = ConcurrentHashMap<String, MutableSet<Socket>>()
    private val destinationLock = Any()

    fun start() {
        if (isRunning.getAndSet(true)) return
        Thread({
            try {
                serverSocket = ServerSocket(port)
                Log.i(TAG, "HTTP server listening on port $port")
                while (isRunning.get()) {
                    val client = try {
                        serverSocket!!.accept()
                    } catch (e: Exception) {
                        if (isRunning.get()) Log.e(TAG, "accept failed", e)
                        break
                    }
                    activeClients += client
                    try {
                        pool.execute {
                            try { handleConnection(client) }
                            finally { activeClients.remove(client) }
                        }
                    } catch (error: Exception) {
                        activeClients.remove(client)
                        runCatching { client.close() }
                        if (isRunning.get()) Log.e(TAG, "could not schedule client", error)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "server error", e)
                isRunning.set(false)
            }
        }, "ls-http-accept").apply { isDaemon = true }.start()
    }

    fun stop() {
        isRunning.set(false)
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        cancelledSessions.addAll(activeUploads.keys)
        activeClients.forEach { runCatching { it.close() } }
        activeClients.clear()
        sessions.keys.toList().forEach { handler.onSessionCancelled(it) }
        sessions.clear()
        sessionFiles.clear()
    }

    // ── Connection handling ───────────────────────────────────────────────────

    private fun handleConnection(client: Socket) {
        try {
            client.soTimeout = 30_000
            val input = BufferedInputStream(client.getInputStream(), CHUNK_SIZE)
            val out = client.getOutputStream()

            val head = readHead(input)
            if (head == null) {
                respondJson(out, 400, """{"message":"Bad Request"}""")
                return
            }

            when {
                head.method == "GET" && head.path == "/api/localsend/v2/info" -> handleInfo(out)
                head.method == "POST" && head.path == "/api/localsend/v2/register" -> handleRegister(out)
                head.method == "POST" && head.path == "/api/localsend/v2/prepare-upload" ->
                    handlePrepareUpload(
                        out,
                        readBodyString(input, head.contentLength),
                        client.inetAddress?.hostAddress.orEmpty(),
                    )
                head.method == "POST" && head.path == "/api/localsend/v2/upload" ->
                    handleUpload(input, out, head, client)
                head.method == "POST" && head.path == "/api/localsend/v2/cancel" -> {
                    val sessionId = head.query["sessionId"].orEmpty()
                    cancelledSessions.add(sessionId)
                    activeUploads[sessionId]?.toList()?.forEach { runCatching { it.close() } }
                    if (activeUploads[sessionId].isNullOrEmpty()) cancelledSessions.remove(sessionId)
                    sessions.remove(sessionId)
                    sessionFiles.remove(sessionId)
                    handler.onSessionCancelled(sessionId)
                    respondJson(out, 200, "{}")
                }
                else -> respondJson(out, 404, """{"message":"Not Found"}""")
            }
        } catch (e: Exception) {
            Log.e(TAG, "connection error", e)
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun handleInfo(out: OutputStream) {
        respondJson(out, 200, moshi.adapter(DeviceInfo::class.java).toJson(handler.deviceInfo()))
    }

    private fun handleRegister(out: OutputStream) {
        // Discovery handshake: reply with our own info so the caller learns us.
        respondJson(out, 200, moshi.adapter(DeviceInfo::class.java).toJson(handler.deviceInfo()))
    }

    private fun handlePrepareUpload(out: OutputStream, body: String, remoteIp: String) {
        val request = try {
            moshi.adapter(PrepareUploadRequest::class.java).fromJson(body)
        } catch (e: Exception) {
            Log.w(TAG, "malformed prepare-upload", e)
            null
        }
        if (request == null) {
            respondJson(out, 400, """{"message":"Invalid JSON"}""")
            return
        }

        val sessionId = UUID.randomUUID().toString()
        val tokens = ConcurrentHashMap<String, String>()
        request.files.keys.forEach { fileId -> tokens[fileId] = UUID.randomUUID().toString() }
        sessions[sessionId] = tokens
        sessionFiles[sessionId] = request.files

        val accepted = try {
            handler.onPrepareUpload(
                sessionId,
                request.info,
                request.files,
                remoteIp = remoteIp,
            )
        } catch (e: Exception) {
            Log.e(TAG, "onPrepareUpload failed", e)
            false
        }

        if (!accepted) {
            sessions.remove(sessionId)
            sessionFiles.remove(sessionId)
            respondJson(out, 403, """{"message":"Rejected"}""")
            return
        }

        val response = PrepareUploadResponse(sessionId, tokens)
        respondJson(out, 200, moshi.adapter(PrepareUploadResponse::class.java).toJson(response))
    }

    private fun handleUpload(input: InputStream, out: OutputStream, head: Head, client: Socket) {
        val sessionId = head.query["sessionId"].orEmpty()
        val fileId = head.query["fileId"].orEmpty()
        val token = head.query["token"].orEmpty()

        val tokens = sessions[sessionId]
        val expected = tokens?.get(fileId)
        if (tokens == null || expected == null || expected != token) {
            respondJson(out, 403, """{"message":"Invalid session or token"}""")
            return
        }
        val metadata = sessionFiles[sessionId]?.get(fileId)
        if (metadata == null) {
            respondJson(out, 400, """{"message":"Unknown file"}""")
            return
        }

        // reqwest (used by the official LocalSend sender) wraps a streamed
        // upload body without a Content-Length, so HTTP/1.1 switches to
        // chunked transfer encoding. Decode it before writing or hashing;
        // otherwise the chunk-size framing ends up inside the "received" file.
        val bodyInput: InputStream = if (head.isChunked) ChunkedInputStream(input) else input
        val total = if (metadata.size > 0) metadata.size else head.contentLength
        activeUploads.computeIfAbsent(sessionId) { ConcurrentHashMap.newKeySet() }.add(client)
        val dir = handler.saveDirectory().apply { mkdirs() }
        val safeName = sanitiseFileName(metadata.fileName)
        val tmp = File(dir, "$safeName.${UUID.randomUUID()}.localsend_tmp")
        var finalFile: File? = null

        var received = 0L
        var lastTime = System.currentTimeMillis()
        var lastBytes = 0L
        var speed = 0L
        var uploadCommitted = false

        try {
            FileOutputStream(tmp).use { fos ->
                val buffer = ByteArray(CHUNK_SIZE)
                while (received < total) {
                    if (sessionId in cancelledSessions) break
                    val toRead = minOf(buffer.size.toLong(), total - received).toInt()
                    val read = bodyInput.read(buffer, 0, toRead)
                    if (read == -1) break
                    fos.write(buffer, 0, read)
                    received += read

                    val now = System.currentTimeMillis()
                    if (now - lastTime >= 400) {
                        speed = ((received - lastBytes) * 1000L) / (now - lastTime)
                        lastTime = now
                        lastBytes = received
                        handler.onUploadProgress(sessionId, fileId, received, total, speed)
                    }
                }
                fos.flush()
                fos.fd.sync()
            }

            if (sessionId in cancelledSessions) {
                tmp.delete()
                return
            }

            // Report the last received byte before disk finalization and checksum
            // work, which can take noticeable time on large files / slow storage.
            handler.onUploadProgress(sessionId, fileId, received, total, speed)

            if (total > 0 && received < total) {
                // Peer dropped the connection: keep what we got, flag it clearly.
                val incompleteFile = moveToUniqueDestination(tmp, dir, safeName)
                val savedPath = incompleteFile?.absolutePath ?: tmp.absolutePath
                handler.onUploadIncomplete(sessionId, fileId, received, total, savedPath)
                respondJson(out, 500, """{"message":"Transfer incomplete"}""")
                return
            }

            handler.onUploadStage(sessionId, TransferStage.FINALIZING)
            val destination = moveToUniqueDestination(tmp, dir, safeName)
                ?: error("Could not finalize uploaded file")
            finalFile = destination
            val needsVerification = !metadata.sha256.isNullOrEmpty() && handler.shouldVerifyChecksum()
            if (needsVerification) {
                handler.onUploadStage(sessionId, TransferStage.VERIFYING)
            }
            val verified = !needsVerification || verifySha256(
                destination,
                metadata.sha256,
                shouldCancel = { sessionId in cancelledSessions },
            ) { checked, size -> handler.onUploadVerificationProgress(sessionId, checked, size) }
            if (sessionId in cancelledSessions) {
                destination.delete()
                return
            }
            handler.onUploadComplete(sessionId, fileId, destination.absolutePath, verified)
            uploadCommitted = verified
            if (verified) respondJson(out, 200, "{}")
            else respondJson(out, 422, """{"message":"Checksum verification failed"}""")
        } catch (e: Exception) {
            if (sessionId in cancelledSessions) {
                tmp.delete()
                finalFile?.delete()
            } else if (uploadCommitted) {
                // The destination is already committed. A lost response must
                // not delete a good file or reverse its completed UI state.
                Log.w(TAG, "upload response failed after commit for $fileId", e)
            } else {
                Log.e(TAG, "upload failed for $fileId", e)
                FirebaseDiagnostics.recordException(e)
                if (received in 1 until total) {
                    val partialFile = moveToUniqueDestination(tmp, dir, safeName)
                    val savedPath = partialFile?.absolutePath ?: tmp.absolutePath
                    handler.onUploadIncomplete(
                        sessionId, fileId, received, total,
                        savedPath,
                    )
                } else {
                    val recoverable = listOfNotNull(tmp.takeIf { it.exists() }, finalFile?.takeIf { it.exists() })
                        .firstOrNull()
                    if (recoverable == null) {
                        tmp.delete()
                        finalFile?.delete()
                    }
                    handler.onUploadFailed(
                        sessionId,
                        fileId,
                        e.message ?: "Upload could not be saved",
                        recoverable?.absolutePath,
                    )
                }
            }
            runCatching { respondJson(out, 500, """{"message":"Upload failed"}""") }
        } finally {
            activeUploads[sessionId]?.let { uploads ->
                uploads.remove(client)
                if (uploads.isEmpty()) {
                    activeUploads.remove(sessionId, uploads)
                    cancelledSessions.remove(sessionId)
                }
            }
            tokens.remove(fileId) // tokens are single-use
            if (sessions[sessionId]?.isEmpty() == true) {
                sessions.remove(sessionId)
                sessionFiles.remove(sessionId)
                cancelledSessions.remove(sessionId)
            }
        }
    }

    // ── HTTP parsing helpers ──────────────────────────────────────────────────

    private class Head(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
    ) {
        val contentLength: Long get() = headers["content-length"]?.toLongOrNull() ?: 0L
        val isChunked: Boolean
            get() = headers["transfer-encoding"]
                ?.split(',')
                ?.any { it.trim().equals("chunked", ignoreCase = true) } == true
    }

    /**
     * Decodes an HTTP/1.1 chunked request body.
     *
     * LocalSend senders stream uploads with reqwest's `Body::wrap_stream`,
     * which does not provide a length. The wire format is therefore:
     * `size CRLF data CRLF`, repeated, followed by a zero-size chunk and
     * optional trailers. Reading the socket without this layer silently
     * saves the framing bytes as file content.
     */
    private class ChunkedInputStream(private val source: InputStream) : InputStream() {
        private var remainingInChunk = 0L
        private var finished = false

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (finished) return -1
            while (remainingInChunk == 0L) {
                if (!startNextChunk()) return -1
            }
            val requested = minOf(len.toLong(), remainingInChunk).toInt()
            val read = source.read(b, off, requested)
            if (read == -1) throw EOFException("Chunked body ended early")
            remainingInChunk -= read
            if (remainingInChunk == 0L) consumeChunkTerminator()
            return read
        }

        /** Returns false at the terminal zero-size chunk. */
        private fun startNextChunk(): Boolean {
            val line = readLine()
            val sizeText = line.substringBefore(';').trim()
            val size = sizeText.toLongOrNull(16)
                ?: throw IOException("Invalid chunk size")
            if (size < 0) throw IOException("Invalid chunk size")
            if (size == 0L) {
                consumeTrailers()
                finished = true
                return false
            }
            remainingInChunk = size
            return true
        }

        private fun consumeChunkTerminator() {
            val cr = source.read()
            val lf = source.read()
            if (cr != '\r'.code || lf != '\n'.code) {
                throw IOException("Malformed chunk terminator")
            }
        }

        private fun readLine(): String {
            val line = ByteArrayOutputStream(64)
            while (true) {
                val b = source.read()
                if (b == -1) throw EOFException("Chunked body ended early")
                if (b == '\n'.code) break
                if (b != '\r'.code) line.write(b)
                if (line.size() > 8192) throw IOException("Chunk header too long")
            }
            return line.toString("US-ASCII")
        }

        private fun consumeTrailers() {
            var count = 0
            while (true) {
                if (readLine().isEmpty()) return
                if (++count > 64) throw IOException("Too many chunk trailers")
            }
        }
    }

    /**
     * Reads the request head (request line + headers) from [input], consuming
     * exactly up to the terminating CRLFCRLF. Body bytes remain untouched in
     * the stream for the caller to read.
     */
    private fun readHead(input: BufferedInputStream): Head? {
        val headBytes = ByteArrayOutputStream(512)
        var tail = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headBytes.write(b)
            tail = (tail shl 8) or (b and 0xFF)
            if (tail == CRLFCRLF) break
            if (headBytes.size() > MAX_HEAD_BYTES) return null
        }

        val text = headBytes.toString("ISO-8859-1")
        val lines = text.split("\r\n")
        if (lines.isEmpty()) return null

        val requestLine = lines[0].split(" ")
        if (requestLine.size < 2) return null
        val method = requestLine[0].uppercase()
        val target = requestLine[1]
        val qIndex = target.indexOf('?')
        val path = if (qIndex >= 0) target.substring(0, qIndex) else target
        val query = if (qIndex >= 0) parseQuery(target.substring(qIndex + 1)) else emptyMap()

        val headers = HashMap<String, String>(8)
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) continue
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] =
                    line.substring(colon + 1).trim()
            }
        }
        return Head(method, path, query, headers)
    }

    private fun readBodyString(input: InputStream, contentLength: Long): String {
        if (contentLength <= 0 || contentLength > MAX_HEAD_BYTES) return ""
        val bytes = ByteArray(contentLength.toInt())
        var offset = 0
        while (offset < bytes.size) {
            val read = input.read(bytes, offset, bytes.size - offset)
            if (read == -1) break
            offset += read
        }
        return String(bytes, 0, offset, Charsets.UTF_8)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val map = HashMap<String, String>(4)
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val value = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                map[key] = value
            }
        }
        return map
    }

    private fun respondJson(out: OutputStream, status: Int, json: String) {
        val body = json.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            422 -> "Unprocessable Entity"
            500 -> "Internal Server Error"
            else -> "Error"
        }
        val header = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: application/json\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    // ── File helpers ──────────────────────────────────────────────────────────

    private fun sanitiseFileName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim()
        return cleaned.ifEmpty { "file" }
    }

    /** Avoids overwriting an existing file by appending " (1)", " (2)" … */
    private fun uniqueDestination(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($i)$ext")
            i++
        }
        return candidate
    }

    /** Reserve the destination choice across concurrent requests in this process. */
    private fun moveToUniqueDestination(source: File, dir: File, name: String): File? = synchronized(destinationLock) {
        val destination = uniqueDestination(dir, name)
        if (source.renameTo(destination)) destination else null
    }

    private fun verifySha256(
        file: File,
        expected: String,
        shouldCancel: () -> Boolean,
        onProgress: (Long, Long) -> Unit,
    ): Boolean = try {
        val digest = MessageDigest.getInstance("SHA-256")
        val total = file.length()
        var checked = 0L
        var lastReport = System.currentTimeMillis()
        onProgress(0L, total)
        file.inputStream().use { ins ->
            // Large reads: far fewer syscalls on slow TV flash than 64 KB.
            val buf = ByteArray(1024 * 1024)
            var n: Int
            while (ins.read(buf).also { n = it } != -1) {
                if (shouldCancel()) throw java.io.InterruptedIOException("Transfer cancelled")
                digest.update(buf, 0, n)
                checked += n
                val now = System.currentTimeMillis()
                if (now - lastReport >= 150L || checked == total) {
                    onProgress(checked, total)
                    lastReport = now
                }
            }
        }
        onProgress(total, total)
        digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, ignoreCase = true)
    } catch (e: Exception) {
        Log.w(TAG, "sha256 check failed", e)
        false
    }
}
