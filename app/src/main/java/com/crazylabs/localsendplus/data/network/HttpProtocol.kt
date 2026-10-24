package com.crazylabs.localsendplus.data.network

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder

private const val MAX_HEAD_BYTES = 64 * 1024
private const val CRLFCRLF = 0x0D0A0D0A

internal class Head(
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

internal fun respondJson(out: OutputStream, status: Int, json: String) {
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
