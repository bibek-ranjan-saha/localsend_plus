package com.crazylabs.localsendplus.data.network

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder

private const val MAX_HEAD_BYTES = 64 * 1024
private const val MAX_HEADERS = 64
private const val MAX_QUERY_PARAMS = 32
private const val MAX_CHUNK_BYTES = 16L * 1024 * 1024
private const val CRLFCRLF = 0x0D0A0D0A

internal class Head(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
) {
    val contentLength: Long get() = headers["content-length"]?.toLongOrNull() ?: 0L
    val isChunked: Boolean
        get() = headers["transfer-encoding"]?.split(',')?.any { it.trim().equals("chunked", ignoreCase = true) } == true
}

internal class ChunkedInputStream(private val source: InputStream) : InputStream() {
    private var remainingInChunk = 0L
    private var finished = false

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 0xFF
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

    private fun startNextChunk(): Boolean {
        val sizeText = readLine().substringBefore(';').trim()
        val size = sizeText.toLongOrNull(16) ?: throw IOException("Invalid chunk size")
        if (size < 0 || size > MAX_CHUNK_BYTES) throw IOException("Invalid chunk size")
        if (size == 0L) {
            consumeTrailers()
            finished = true
            return false
        }
        remainingInChunk = size
        return true
    }

    private fun consumeChunkTerminator() {
        if (source.read() != '\r'.code || source.read() != '\n'.code) throw IOException("Malformed chunk terminator")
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
        while (readLine().isNotEmpty()) {
            if (++count > 64) throw IOException("Too many chunk trailers")
        }
    }
}

internal fun readHead(input: BufferedInputStream): Head? {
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

    val lines = headBytes.toString("ISO-8859-1").split("\r\n")
    if (lines.isEmpty()) return null
    val requestLine = lines[0].split(" ")
    if (requestLine.size < 2) return null
    val method = requestLine[0].uppercase()
    val target = requestLine[1]
    val qIndex = target.indexOf('?')
    val path = if (qIndex >= 0) target.substring(0, qIndex) else target
    val query = if (qIndex >= 0) parseQuery(target.substring(qIndex + 1)) else emptyMap()

    val headers = HashMap<String, String>(8)
    for (i in 1 until minOf(lines.size, MAX_HEADERS + 1)) {
        val line = lines[i]
        if (line.isEmpty()) continue
        val colon = line.indexOf(':')
        if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
    }
    return Head(method, path, query, headers)
}

internal fun readBodyString(input: InputStream, contentLength: Long): String {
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

internal fun parseQuery(query: String): Map<String, String> {
    if (query.isEmpty()) return emptyMap()
    val map = HashMap<String, String>(4)
    for (pair in query.split('&')) {
        if (map.size >= MAX_QUERY_PARAMS) break
        if (pair.isEmpty()) continue
        val eq = pair.indexOf('=')
        if (eq > 0) {
            runCatching {
                map[URLDecoder.decode(pair.substring(0, eq), "UTF-8")] =
                    URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
            }
        }
    }
    return map
}

internal fun respondJson(out: OutputStream, status: Int, json: String) {
    val body = json.toByteArray(Charsets.UTF_8)
    val reason = when (status) {
        200 -> "OK"
        400 -> "Bad Request"
        403 -> "Forbidden"
        404 -> "Not Found"
        422 -> "Unprocessable Entity"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        503 -> "Service Unavailable"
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
