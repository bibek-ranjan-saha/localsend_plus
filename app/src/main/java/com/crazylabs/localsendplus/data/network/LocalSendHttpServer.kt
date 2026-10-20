package com.crazylabs.localsendplus.data.network

import android.util.Log
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.FileMetadata
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.PrepareUploadResponse
import com.squareup.moshi.Moshi
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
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
    fun onUploadComplete(sessionId: String, fileId: String, localPath: String, verified: Boolean)
    fun onUploadIncomplete(sessionId: String, fileId: String, received: Long, total: Long, localPath: String?)
    fun onSessionCancelled(sessionId: String)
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
        private const val CHUNK_SIZE = 64 * 1024
        private const val MAX_HEAD_BYTES = 64 * 1024
        private const val CRLFCRLF = 0x0D0A0D0A
    }

    private val isRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "ls-http").apply { isDaemon = true }
    }

    // sessionId -> (fileId -> single-use token)
    private val sessions = ConcurrentHashMap<String, MutableMap<String, String>>()
    private val sessionFiles = ConcurrentHashMap<String, Map<String, FileMetadata>>()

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
                    pool.execute { handleConnection(client) }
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
                    handleUpload(input, out, head)
                head.method == "POST" && head.path == "/api/localsend/v2/cancel" -> {
                    val sessionId = head.query["sessionId"].orEmpty()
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

    private fun handleUpload(input: InputStream, out: OutputStream, head: Head) {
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

        val total = if (head.contentLength > 0) head.contentLength else metadata.size
        val dir = handler.saveDirectory().apply { mkdirs() }
        val safeName = sanitiseFileName(metadata.fileName)
        val tmp = File(dir, "$safeName.localsend_tmp")
        val finalFile = uniqueDestination(dir, safeName)

        var received = 0L
        var lastTime = System.currentTimeMillis()
        var lastBytes = 0L
        var speed = 0L

        try {
            FileOutputStream(tmp).use { fos ->
                val buffer = ByteArray(CHUNK_SIZE)
                while (received < total) {
                    val toRead = minOf(buffer.size.toLong(), total - received).toInt()
                    val read = input.read(buffer, 0, toRead)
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
            }

            if (total > 0 && received < total) {
                // Peer dropped the connection: keep what we got, flag it clearly.
                if (tmp.exists() && !tmp.renameTo(finalFile)) error("Could not save incomplete upload")
                handler.onUploadIncomplete(sessionId, fileId, received, total, finalFile.absolutePath)
                respondJson(out, 500, """{"message":"Transfer incomplete"}""")
                return
            }

            if (!tmp.renameTo(finalFile)) error("Could not finalize uploaded file")
            val verified = metadata.sha256.isNullOrEmpty() || verifySha256(finalFile, metadata.sha256)
            handler.onUploadProgress(sessionId, fileId, received, total, speed)
            handler.onUploadComplete(sessionId, fileId, finalFile.absolutePath, verified)
            respondJson(out, 200, "{}")
        } catch (e: Exception) {
            Log.e(TAG, "upload failed for $fileId", e)
            FirebaseDiagnostics.recordException(e)
            if (received in 1 until total) {
                if (tmp.exists()) tmp.renameTo(finalFile)
                handler.onUploadIncomplete(
                    sessionId, fileId, received, total,
                    if (finalFile.exists()) finalFile.absolutePath else tmp.absolutePath,
                )
            } else {
                tmp.delete()
            }
            respondJson(out, 500, """{"message":"Upload failed"}""")
        } finally {
            tokens.remove(fileId) // tokens are single-use
            if (sessions[sessionId]?.isEmpty() == true) {
                sessions.remove(sessionId)
                sessionFiles.remove(sessionId)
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

    private fun verifySha256(file: File, expected: String): Boolean = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(64 * 1024)
            var n: Int
            while (ins.read(buf).also { n = it } != -1) digest.update(buf, 0, n)
        }
        digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, ignoreCase = true)
    } catch (e: Exception) {
        Log.w(TAG, "sha256 check failed", e)
        false
    }
}
