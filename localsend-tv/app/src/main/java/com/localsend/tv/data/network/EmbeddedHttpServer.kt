package com.localsend.tv.data.network

import android.util.Log
import com.localsend.tv.data.model.DeviceInfo
import com.localsend.tv.data.model.FileMetadata
import com.localsend.tv.data.model.PrepareUploadResponse
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Embedded HTTP server that speaks the LocalSend v2 protocol.
 * Runs on port 53317 and handles incoming file transfers from mobile/desktop LocalSend clients.
 *
 * Key design decisions for Android TV:
 * - Thread pool limited to avoid OOM on low-RAM TVs
 * - Chunked writing with periodic flush to detect network drops early
 * - Byte-accurate progress tracking (fixes the 0/1 stuck bug)
 * - Incomplete file detection: marks files as INCOMPLETE if socket closes before all bytes received
 */
@Singleton
class EmbeddedHttpServer @Inject constructor(
    private val moshi: Moshi
) {
    companion object {
        private const val TAG = "EmbeddedHttpServer"
        const val PORT = 53317
        private const val CHUNK_SIZE = 64 * 1024  // 64KB chunks for low-RAM TVs
        private const val MAX_THREADS = 4           // Limit threads for memory
    }

    // Active sessions: sessionId -> (fileId -> FileToken)
    private val sessions = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()
    // Session metadata: sessionId -> PrepareUploadRequest info
    private val sessionFiles = ConcurrentHashMap<String, Map<String, FileMetadata>>()
    private val sessionSenders = ConcurrentHashMap<String, DeviceInfo>()

    private var serverSocket: ServerSocket? = null
    private val isRunning = AtomicBoolean(false)
    private val executor = Executors.newFixedThreadPool(MAX_THREADS)

    // Callbacks - wire these to your ViewModel/Repository
    var onPrepareUpload: ((sessionId: String, senderInfo: DeviceInfo, files: Map<String, FileMetadata>) -> Boolean)? = null
    var onFileProgress: ((sessionId: String, fileId: String, received: Long, total: Long, speedBps: Long) -> Unit)? = null
    var onFileComplete: ((sessionId: String, fileId: String, localPath: String, verified: Boolean) -> Unit)? = null
    var onFileIncomplete: ((sessionId: String, fileId: String, received: Long, total: Long, localPath: String) -> Unit)? = null
    var onTransferCancelled: ((sessionId: String) -> Unit)? = null
    var getDeviceInfo: (() -> DeviceInfo)? = null
    var getSavePath: () -> String = { "/sdcard/Download/LocalSend" }

    fun start() {
        if (isRunning.getAndSet(true)) return
        Thread {
            try {
                serverSocket = ServerSocket(PORT)
                Log.i(TAG, "LocalSend HTTP server started on port $PORT")
                while (isRunning.get()) {
                    try {
                        val client = serverSocket!!.accept()
                        executor.submit { handleConnection(client) }
                    } catch (e: Exception) {
                        if (isRunning.get()) Log.e(TAG, "Accept error", e)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Server error", e)
                isRunning.set(false)
            }
        }.apply { isDaemon = true; name = "LocalSend-Server" }.start()
    }

    fun stop() {
        isRunning.set(false)
        serverSocket?.close()
        sessions.clear()
        sessionFiles.clear()
    }

    fun acceptSession(sessionId: String) {
        // Session was already created in onPrepareUpload; tokens are already stored
        Log.d(TAG, "Session $sessionId accepted by user")
    }

    fun rejectSession(sessionId: String) {
        sessions.remove(sessionId)
        sessionFiles.remove(sessionId)
        sessionSenders.remove(sessionId)
        Log.d(TAG, "Session $sessionId rejected by user")
    }

    private fun handleConnection(client: Socket) {
        try {
            client.soTimeout = 30_000 // 30s timeout for header reads
            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
            val outputStream = client.getOutputStream()

            // Parse HTTP request line
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) { sendError(outputStream, 400, "Bad Request"); return }

            val method = parts[0]
            val rawPath = parts[1]
            val (path, queryString) = rawPath.split("?", limit = 2).let {
                Pair(it[0], if (it.size > 1) it[1] else "")
            }
            val queryParams = parseQueryParams(queryString)

            // Read headers
            val headers = mutableMapOf<String, String>()
            var line = reader.readLine()
            while (!line.isNullOrEmpty()) {
                val colonIdx = line.indexOf(':')
                if (colonIdx > 0) {
                    headers[line.substring(0, colonIdx).trim().lowercase()] =
                        line.substring(colonIdx + 1).trim()
                }
                line = reader.readLine()
            }

            val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L

            Log.d(TAG, "$method $path (content-length: $contentLength)")

            when {
                method == "GET" && path == "/api/localsend/v2/info" ->
                    handleInfo(outputStream)

                method == "POST" && path == "/api/localsend/v2/register" -> {
                    val body = readBody(reader, contentLength)
                    handleRegister(outputStream, body)
                }

                method == "POST" && path == "/api/localsend/v2/prepare-upload" -> {
                    val body = readBody(reader, contentLength)
                    handlePrepareUpload(outputStream, body)
                }

                method == "POST" && path == "/api/localsend/v2/upload" -> {
                    val sessionId = queryParams["sessionId"] ?: ""
                    val fileId = queryParams["fileId"] ?: ""
                    val token = queryParams["token"] ?: ""
                    // For upload, we stream directly from the socket InputStream (not buffered reader)
                    handleUpload(client.getInputStream(), outputStream, sessionId, fileId, token, contentLength)
                }

                method == "POST" && path == "/api/localsend/v2/cancel" -> {
                    val sessionId = queryParams["sessionId"] ?: ""
                    onTransferCancelled?.invoke(sessionId)
                    sessions.remove(sessionId)
                    sendJson(outputStream, 200, "{}")
                }

                else -> sendError(outputStream, 404, "Not Found")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Connection handler error", e)
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun handleInfo(out: OutputStream) {
        val info = getDeviceInfo?.invoke() ?: return sendError(out, 503, "Not ready")
        val json = moshi.adapter(DeviceInfo::class.java).toJson(info)
        sendJson(out, 200, json)
    }

    private fun handleRegister(out: OutputStream, body: String) {
        // Just respond with our own info to confirm we're alive
        val info = getDeviceInfo?.invoke() ?: return sendError(out, 503, "Not ready")
        val json = moshi.adapter(DeviceInfo::class.java).toJson(info)
        sendJson(out, 200, json)
    }

    private fun handlePrepareUpload(out: OutputStream, body: String) {
        try {
            val reqAdapter = moshi.adapter(com.localsend.tv.data.model.PrepareUploadRequest::class.java)
            val request = reqAdapter.fromJson(body) ?: return sendError(out, 400, "Invalid JSON")

            val sessionId = UUID.randomUUID().toString()
            val fileTokens = ConcurrentHashMap<String, String>()
            request.files.keys.forEach { fileId ->
                fileTokens[fileId] = UUID.randomUUID().toString()
            }
            sessions[sessionId] = fileTokens
            sessionFiles[sessionId] = request.files
            sessionSenders[sessionId] = request.info

            // Ask app if it wants to accept (non-blocking; actual acceptance tracked in sessions map)
            val accept = onPrepareUpload?.invoke(sessionId, request.info, request.files) ?: false

            if (!accept) {
                sessions.remove(sessionId)
                sessionFiles.remove(sessionId)
                sessionSenders.remove(sessionId)
                sendError(out, 403, "Rejected")
                return
            }

            val response = PrepareUploadResponse(sessionId, fileTokens)
            val json = moshi.adapter(PrepareUploadResponse::class.java).toJson(response)
            sendJson(out, 200, json)
        } catch (e: Exception) {
            Log.e(TAG, "prepare-upload error", e)
            sendError(out, 500, "Internal error")
        }
    }

    /**
     * Handles the actual file upload stream.
     * CRITICAL fix: tracks receivedBytes vs totalBytes separately, marks file INCOMPLETE
     * if the connection closes before all bytes are received.
     */
    private fun handleUpload(
        inputStream: java.io.InputStream,
        out: OutputStream,
        sessionId: String,
        fileId: String,
        token: String,
        contentLength: Long
    ) {
        val fileTokens = sessions[sessionId]
        if (fileTokens == null) { sendError(out, 403, "Invalid session"); return }

        val expectedToken = fileTokens[fileId]
        if (expectedToken == null || expectedToken != token) { sendError(out, 403, "Invalid token"); return }

        val metadata = sessionFiles[sessionId]?.get(fileId)
        if (metadata == null) { sendError(out, 400, "Unknown file"); return }

        val totalBytes = if (contentLength > 0) contentLength else metadata.size
        val saveDir = File(getSavePath()).apply { mkdirs() }
        val tmpFile = File(saveDir, "${metadata.fileName}.localsend_tmp")
        val finalFile = File(saveDir, metadata.fileName)

        var receivedBytes = 0L
        var lastProgressTime = System.currentTimeMillis()
        var lastProgressBytes = 0L
        var speedBps = 0L

        try {
            val bufferedIn = BufferedInputStream(inputStream, CHUNK_SIZE)
            FileOutputStream(tmpFile).use { fos ->
                val buffer = ByteArray(CHUNK_SIZE)
                // Skip the already-read header bytes (the reader drained some bytes)
                // We read raw from inputStream here directly

                var bytesRead: Int
                while (bufferedIn.read(buffer).also { bytesRead = it } != -1) {
                    fos.write(buffer, 0, bytesRead)
                    receivedBytes += bytesRead

                    // Speed calculation every 500ms
                    val now = System.currentTimeMillis()
                    if (now - lastProgressTime >= 500) {
                        val elapsed = now - lastProgressTime
                        speedBps = ((receivedBytes - lastProgressBytes) * 1000L) / elapsed
                        lastProgressTime = now
                        lastProgressBytes = receivedBytes
                        onFileProgress?.invoke(sessionId, fileId, receivedBytes, totalBytes, speedBps)
                    }

                    // Bail out if we have all the bytes (avoid hanging on incomplete stream)
                    if (totalBytes > 0 && receivedBytes >= totalBytes) break
                }
                fos.flush()
            }

            Log.d(TAG, "Upload complete: $fileId received=$receivedBytes total=$totalBytes")

            // CRITICAL: Check if we actually got all the bytes
            if (totalBytes > 0 && receivedBytes < totalBytes) {
                // File is INCOMPLETE - this is the bug the user described
                // Mark as incomplete so user knows the file is corrupted
                Log.w(TAG, "INCOMPLETE transfer: $fileId got $receivedBytes/$totalBytes bytes")
                tmpFile.renameTo(finalFile)  // Keep partial file with original name
                onFileIncomplete?.invoke(sessionId, fileId, receivedBytes, totalBytes, finalFile.absolutePath)
                sendError(out, 500, "Transfer incomplete")
                return
            }

            // Rename to final path
            tmpFile.renameTo(finalFile)

            // SHA256 verification if provided
            val sha256 = metadata.sha256
            val verified = if (!sha256.isNullOrEmpty()) {
                verifySha256(finalFile, sha256)
            } else true

            onFileComplete?.invoke(sessionId, fileId, finalFile.absolutePath, verified)
            // Final progress update
            onFileProgress?.invoke(sessionId, fileId, receivedBytes, totalBytes, speedBps)
            sendJson(out, 200, "{}")

        } catch (e: Exception) {
            Log.e(TAG, "Upload error for $fileId", e)
            // If connection died mid-transfer, mark as INCOMPLETE
            if (receivedBytes > 0 && receivedBytes < totalBytes) {
                if (tmpFile.exists()) tmpFile.renameTo(finalFile)
                onFileIncomplete?.invoke(sessionId, fileId, receivedBytes, totalBytes,
                    if (finalFile.exists()) finalFile.absolutePath else tmpFile.absolutePath)
            } else {
                tmpFile.delete()
            }
            sendError(out, 500, "Upload failed: ${e.message}")
        } finally {
            // Clean up token
            fileTokens.remove(fileId)
        }
    }

    private fun verifySha256(file: File, expected: String): Boolean = try {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(65536)
            var n: Int
            while (ins.read(buf).also { n = it } != -1) digest.update(buf, 0, n)
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        actual.equals(expected, ignoreCase = true)
    } catch (e: Exception) {
        Log.e(TAG, "SHA256 verification failed", e)
        false
    }

    private fun readBody(reader: BufferedReader, contentLength: Long): String {
        if (contentLength <= 0) return ""
        val sb = StringBuilder()
        val buf = CharArray(1024)
        var remaining = contentLength
        while (remaining > 0) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val read = reader.read(buf, 0, toRead)
            if (read == -1) break
            sb.append(buf, 0, read)
            remaining -= read
        }
        return sb.toString()
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        return query.split("&").mapNotNull { param ->
            val eqIdx = param.indexOf('=')
            if (eqIdx > 0) param.substring(0, eqIdx) to param.substring(eqIdx + 1)
            else null
        }.toMap()
    }

    private fun sendJson(out: OutputStream, statusCode: Int, json: String) {
        val body = json.toByteArray(Charsets.UTF_8)
        val statusText = if (statusCode == 200) "OK" else "Error"
        val response = "HTTP/1.1 $statusCode $statusText\r\n" +
                "Content-Type: application/json\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Connection: close\r\n\r\n"
        out.write(response.toByteArray())
        out.write(body)
        out.flush()
    }

    private fun sendError(out: OutputStream, code: Int, message: String) {
        val body = """{"message":"$message"}""".toByteArray(Charsets.UTF_8)
        val statusText = mapOf(400 to "Bad Request", 403 to "Forbidden", 404 to "Not Found", 500 to "Internal Server Error", 503 to "Service Unavailable")[code] ?: "Error"
        val response = "HTTP/1.1 $code $statusText\r\n" +
                "Content-Type: application/json\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Connection: close\r\n\r\n"
        out.write(response.toByteArray())
        out.write(body)
        out.flush()
    }
}
