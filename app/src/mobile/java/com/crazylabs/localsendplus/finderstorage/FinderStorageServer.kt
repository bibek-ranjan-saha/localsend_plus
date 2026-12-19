package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import android.os.Build
import android.util.Log
import com.crazylabs.localsendplus.data.SettingsStore
import com.squareup.moshi.Moshi
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLServerSocket

/**
 * Dedicated TLS HTTP server for mobile-only macOS Finder storage integration.
 * Runs independently from LocalSendHttpServer (port 53317) and never starts on Android TV.
 */
class FinderStorageServer(
    private val context: Context,
    private val settings: SettingsStore,
    private val moshi: Moshi,
    val pairingManager: FinderPairingManager,
    private val fileSystem: FinderFileSystem = FinderFileSystem(context, settings),
    private val preferredPort: Int = DEFAULT_PORT,
) {
    companion object {
        private const val TAG = "FinderStorageServer"
        const val DEFAULT_PORT = 53319
        private const val IO_BUFFER = 128 * 1024
        private const val MAX_JSON_BODY = 64 * 1024
    }

    private val running = AtomicBoolean(false)
    private var serverSocket: SSLServerSocket? = null
    private val activeClients = ConcurrentHashMap.newKeySet<Socket>()
    private val nsdAdvertiser = FinderNsdAdvertiser(context)
    private val pool = ThreadPoolExecutor(2, 16, 30L, TimeUnit.SECONDS, SynchronousQueue()) { r ->
        Thread(r, "ls-finder-tls").apply { isDaemon = true }
    }

    @Volatile
    var listeningPort: Int = 0
        private set

    private val infoAdapter = moshi.adapter(FinderInfoDto::class.java)
    private val pairStartReqAdapter = moshi.adapter(FinderPairStartRequestDto::class.java)
    private val pairStartRespAdapter = moshi.adapter(FinderPairStartResponseDto::class.java)
    private val pairConfirmReqAdapter = moshi.adapter(FinderPairConfirmRequestDto::class.java)
    private val pairConfirmRespAdapter = moshi.adapter(FinderPairConfirmResponseDto::class.java)
    private val itemAdapter = moshi.adapter(FinderItemDto::class.java)
    private val listAdapter = moshi.adapter(FinderListResponseDto::class.java)
    private val createFolderAdapter = moshi.adapter(FinderCreateFolderRequestDto::class.java)
    private val modifyItemAdapter = moshi.adapter(FinderModifyItemRequestDto::class.java)
    private val errorAdapter = moshi.adapter(FinderErrorDto::class.java)

    val isRunning: Boolean get() = running.get()

    fun start() {
        if (!FinderStorageGate.isMobileSupported(context)) return
        if (running.getAndSet(true)) return

        Thread({
            try {
                val tls = FinderTlsIdentity.loadOrCreate(context)
                val sock = runCatching {
                    tls.serverSocketFactory.createServerSocket(preferredPort) as SSLServerSocket
                }.getOrElse {
                    tls.serverSocketFactory.createServerSocket(0) as SSLServerSocket
                }
                sock.needClientAuth = false
                serverSocket = sock
                listeningPort = sock.localPort

                nsdAdvertiser.start(
                    port = listeningPort,
                    deviceId = settings.fingerprint,
                    alias = settings.deviceName,
                    model = Build.MODEL ?: "Android",
                    certSha256 = tls.certSha256,
                )
                Log.i(TAG, "Finder TLS server listening on port $listeningPort")

                while (running.get()) {
                    val client = try {
                        sock.accept()
                    } catch (e: Exception) {
                        if (running.get()) Log.w(TAG, "accept failed: ${e.message}")
                        break
                    }
                    activeClients += client
                    pool.execute {
                        try {
                            handleClient(client, tls.certSha256)
                        } finally {
                            activeClients.remove(client)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Finder server failed", e)
                running.set(false)
            }
        }, "ls-finder-accept").apply { isDaemon = true }.start()
    }

    fun stop() {
        running.set(false)
        listeningPort = 0
        nsdAdvertiser.stop()
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeClients.forEach { runCatching { it.close() } }
        activeClients.clear()
    }

    private fun handleClient(socket: Socket, certSha256: String) {
        try {
            socket.soTimeout = 30_000
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream(), IO_BUFFER)
            val out = socket.getOutputStream()

            val head = readHttpHead(input) ?: return respondError(out, 400, "bad_request", "Malformed HTTP request")
            val path = head.path

            // Public unauthenticated endpoints: info + pairing handshake over TLS.
            if (head.method == "GET" && path == "/api/finder/v1/info") {
                val dto = FinderInfoDto(
                    deviceId = settings.fingerprint,
                    alias = settings.deviceName,
                    deviceModel = Build.MODEL ?: "Android",
                    protocolVersion = 1,
                    certSha256 = certSha256,
                    hasFullStorageAccess = fileSystem.hasFullStorageAccess(),
                )
                return respondJson(out, 200, infoAdapter.toJson(dto))
            }

            if (head.method == "POST" && path == "/api/finder/v1/pair/start") {
                val body = readBodyText(input, head.contentLength)
                val req = runCatching { pairStartReqAdapter.fromJson(body) }.getOrNull()
                    ?: return respondError(out, 400, "invalid_body", "Expected clientName")
                val challenge = pairingManager.startPairing(req.clientName)
                val resp = FinderPairStartResponseDto(
                    challengeId = challenge.challengeId,
                    expiresAtEpochMs = challenge.expiresAtEpochMs,
                )
                return respondJson(out, 200, pairStartRespAdapter.toJson(resp))
            }

            if (head.method == "POST" && path == "/api/finder/v1/pair/confirm") {
                val body = readBodyText(input, head.contentLength)
                val req = runCatching { pairConfirmReqAdapter.fromJson(body) }.getOrNull()
                    ?: return respondError(out, 400, "invalid_body", "Invalid confirmation payload")
                val token = pairingManager.confirmPairing(req.challengeId, req.code, req.clientName)
                    ?: return respondError(out, 403, "invalid_code", "Invalid or expired pairing code")
                val resp = FinderPairConfirmResponseDto(
                    token = token,
                    deviceId = settings.fingerprint,
                    alias = settings.deviceName,
                    deviceModel = Build.MODEL ?: "Android",
                    certSha256 = certSha256,
                )
                return respondJson(out, 200, pairConfirmRespAdapter.toJson(resp))
            }

            // Authenticated endpoints require Bearer token.
            val authHeader = head.headers["authorization"]
            val bearer = authHeader?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }?.substring(7)
            if (!pairingManager.isAuthorized(bearer)) {
                return respondError(out, 401, "unauthorized", "Pairing or reauthorization required")
            }

            when {
                head.method == "GET" && path == "/api/finder/v1/items" -> {
                    val parentId = head.query["parentId"] ?: FinderFileSystem.ROOT_ID
                    val pageToken = head.query["pageToken"]
                    val limit = head.query["limit"]?.toIntOrNull() ?: 100
                    val result = fileSystem.listChildren(parentId, pageToken, limit)
                        ?: return respondError(out, 404, "not_found", "Parent directory not found")
                    respondJson(out, 200, listAdapter.toJson(result))
                }

                head.method == "GET" && path.startsWith("/api/finder/v1/items/") && path.endsWith("/content") -> {
                    val id = path.removePrefix("/api/finder/v1/items/").removeSuffix("/content")
                    val file = fileSystem.resolveItem(id)
                        ?: return respondError(out, 404, "not_found", "Item not found")
                    if (!file.exists() || file.isDirectory) {
                        return respondError(out, 404, "not_found", "File not found")
                    }
                    streamFileContent(out, file, head.headers["range"])
                }

                head.method == "GET" && path.startsWith("/api/finder/v1/items/") -> {
                    val id = path.removePrefix("/api/finder/v1/items/")
                    val dto = fileSystem.itemDto(id)
                        ?: return respondError(out, 404, "not_found", "Item not found")
                    respondJson(out, 200, itemAdapter.toJson(dto))
                }

                head.method == "POST" && path == "/api/finder/v1/items/upload" -> {
                    val parentId = head.query["parentId"] ?: FinderFileSystem.ROOT_ID
                    val filename = head.query["filename"]
                        ?: return respondError(out, 400, "missing_filename", "filename query parameter required")
                    val len = head.contentLength
                    if (len < 0) return respondError(out, 411, "length_required", "Content-Length required")
                    val limitedStream = BoundedInputStream(input, len)
                    fileSystem.uploadFile(parentId, filename, limitedStream).fold(
                        onSuccess = { respondJson(out, 201, itemAdapter.toJson(it)) },
                        onFailure = { respondError(out, 400, "upload_failed", it.message ?: "Upload failed") },
                    )
                }

                head.method == "POST" && path == "/api/finder/v1/folders" -> {
                    val body = readBodyText(input, head.contentLength)
                    val req = runCatching { createFolderAdapter.fromJson(body) }.getOrNull()
                        ?: return respondError(out, 400, "invalid_body", "Invalid folder request")
                    fileSystem.createFolder(req.parentId, req.name).fold(
                        onSuccess = { respondJson(out, 201, itemAdapter.toJson(it)) },
                        onFailure = { respondError(out, 409, "create_failed", it.message ?: "Folder creation failed") },
                    )
                }

                head.method == "PATCH" && path.startsWith("/api/finder/v1/items/") -> {
                    val id = path.removePrefix("/api/finder/v1/items/")
                    val body = readBodyText(input, head.contentLength)
                    val req = runCatching { modifyItemAdapter.fromJson(body) }.getOrNull()
                        ?: return respondError(out, 400, "invalid_body", "Invalid modify payload")
                    fileSystem.modifyItem(id, req.newName, req.newParentId).fold(
                        onSuccess = { respondJson(out, 200, itemAdapter.toJson(it)) },
                        onFailure = { err ->
                            val status = if (err is NoSuchElementException) 404 else 409
                            respondError(out, status, "modify_failed", err.message ?: "Modify failed")
                        },
                    )
                }

                head.method == "DELETE" && path.startsWith("/api/finder/v1/items/") -> {
                    val id = path.removePrefix("/api/finder/v1/items/")
                    val recursive = head.query["recursive"]?.equals("true", ignoreCase = true) ?: false
                    fileSystem.deleteItem(id, recursive).fold(
                        onSuccess = { respondJson(out, 200, "{}") },
                        onFailure = { respondError(out, 409, "delete_failed", it.message ?: "Delete failed") },
                    )
                }

                else -> respondError(out, 404, "not_found", "Unknown Finder API endpoint")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Client handler error: ${e.message}")
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun streamFileContent(out: OutputStream, file: File, rangeHeader: String?) {
        val totalSize = file.length()
        var start = 0L
        var end = totalSize - 1
        var isPartial = false

        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val spec = rangeHeader.removePrefix("bytes=").substringBefore(',')
            val parts = spec.split('-', limit = 2)
            val parsedStart = parts.getOrNull(0)?.toLongOrNull()
            val parsedEnd = parts.getOrNull(1)?.toLongOrNull()
            if (parsedStart != null && parsedStart in 0 until totalSize) {
                start = parsedStart
                end = (parsedEnd ?: (totalSize - 1)).coerceIn(start, totalSize - 1)
                isPartial = true
            }
        }

        val length = if (totalSize == 0L) 0L else (end - start + 1)
        val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        val headers = buildString {
            append("$statusLine\r\n")
            append("Content-Type: application/octet-stream\r\n")
            append("Accept-Ranges: bytes\r\n")
            if (isPartial) {
                append("Content-Range: bytes $start-$end/$totalSize\r\n")
            }
            append("Content-Length: $length\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))

        if (length > 0L) {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buf = ByteArray(IO_BUFFER)
                var remaining = length
                while (remaining > 0) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val read = raf.read(buf, 0, toRead)
                    if (read == -1) break
                    out.write(buf, 0, read)
                    remaining -= read
                }
            }
        }
        out.flush()
    }

    private fun respondJson(out: OutputStream, status: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status ${reasonPhrase(status)}\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun respondError(out: OutputStream, status: Int, code: String, message: String) {
        respondJson(out, status, errorAdapter.toJson(FinderErrorDto(error = message, code = code)))
    }

    private fun reasonPhrase(status: Int): String = when (status) {
        200 -> "OK"
        201 -> "Created"
        206 -> "Partial Content"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        409 -> "Conflict"
        411 -> "Length Required"
        else -> "Error"
    }

    private data class HttpHead(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val contentLength: Long,
    )

    private fun readHttpHead(input: InputStream): HttpHead? {
        val lineBuf = ByteArrayOutputStream()
        var crlfCount = 0
        while (lineBuf.size() < 16 * 1024) {
            val b = input.read()
            if (b == -1) return null
            lineBuf.write(b)
            val bytes = lineBuf.toByteArray()
            val len = bytes.size
            if (len >= 4 && bytes[len - 4] == '\r'.code.toByte() && bytes[len - 3] == '\n'.code.toByte() &&
                bytes[len - 2] == '\r'.code.toByte() && bytes[len - 1] == '\n'.code.toByte()) {
                crlfCount = 4
                break
            }
        }
        if (crlfCount == 0) return null

        val raw = lineBuf.toString("UTF-8")
        val lines = raw.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val requestParts = lines[0].split(" ")
        if (requestParts.size < 2) return null
        val method = requestParts[0].uppercase()
        val fullTarget = requestParts[1]
        val path = fullTarget.substringBefore('?')
        val queryStr = fullTarget.substringAfter('?', "")
        val query = mutableMapOf<String, String>()
        if (queryStr.isNotEmpty()) {
            for (pair in queryStr.split('&')) {
                val k = URLDecoder.decode(pair.substringBefore('='), "UTF-8")
                val v = URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8")
                if (k.isNotEmpty()) query[k] = v
            }
        }

        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val colon = lines[i].indexOf(':')
            if (colon > 0) {
                headers[lines[i].substring(0, colon).trim().lowercase()] = lines[i].substring(colon + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
        return HttpHead(method, path, query, headers, contentLength)
    }

    private fun readBodyText(input: InputStream, contentLength: Long): String {
        if (contentLength <= 0 || contentLength > MAX_JSON_BODY) return ""
        val buf = ByteArray(contentLength.toInt())
        var readTotal = 0
        while (readTotal < buf.size) {
            val r = input.read(buf, readTotal, buf.size - readTotal)
            if (r == -1) break
            readTotal += r
        }
        return String(buf, 0, readTotal, Charsets.UTF_8)
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        private var remaining: Long,
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0) return -1
            val b = delegate.read()
            if (b != -1) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0) return -1
            val toRead = minOf(len.toLong(), remaining).toInt()
            val n = delegate.read(b, off, toRead)
            if (n > 0) remaining -= n
            return n
        }
    }
}
