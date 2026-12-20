package com.crazylabs.localsendplus.finderstorage

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.io.StringReader
import java.net.URI
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.io.encoding.Base64
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/** Finder uses a read-only mount when the DAV server advertises no locking support. */
internal class FinderWebDav(password: String, private val openShare: () -> FinderShare) {
    private val credential = "localsend:$password".toByteArray(Charsets.UTF_8)

    fun handle(input: InputStream, output: OutputStream) {
        val source = BufferedInputStream(input)
        val out = BufferedOutputStream(output)
        try {
            val request = readRequest(source) ?: return
            when {
                request.method == "OPTIONS" -> reply(out, "200 OK", headers = capabilities)
                !authenticated(request.headers["authorization"]) ->
                    reply(out, "401 Unauthorized", headers = mapOf("WWW-Authenticate" to "Basic realm=\"LocalSend Plus\""))
                request.method !in methods -> reply(out, "405 Method Not Allowed", headers = capabilities)
                else -> serve(request, source, out)
            }
        } finally {
            out.flush()
        }
    }

    private fun serve(request: Request, input: InputStream, out: OutputStream) {
        val rawPath = runCatching { URI(request.target).rawPath }.getOrNull()
            ?.takeIf { it.startsWith('/') } ?: return reply(out, "400 Bad Request")
        val parts = runCatching {
            rawPath.trim('/').split('/').filter(String::isNotEmpty).map { URI("/$it").path.substring(1) }
        }.getOrNull() ?: return reply(out, "400 Bad Request")
        val share = openShare()
        val entry = share.resolve(parts) ?: return reply(out, "404 Not Found")
        when (request.method) {
            "PROPFIND" -> {
                val depth = request.headers["depth"] ?: "infinity"
                if (depth != "0" && depth != "1") {
                    val error = """<error xmlns="DAV:"><propfind-finite-depth/></error>""".toByteArray()
                    return reply(out, "403 Forbidden", body = error, headers = xmlHeaders)
                }
                val properties = readProperties(request, input) ?: return reply(out, "400 Bad Request")
                val children = if (entry.isDirectory && depth == "1") {
                    share.children(entry) ?: return reply(out, "403 Forbidden")
                } else emptyList()
                headers(out, "207 Multi-Status", xmlHeaders)
                out.writeText("""<?xml version="1.0" encoding="utf-8"?><multistatus xmlns="DAV:">""")
                val path = parts.joinToString(separator = "") { encodeSegment(it) }.ifEmpty { "/" }
                val href = if (entry.isDirectory) path.trimEnd('/') + "/" else path
                out.writeText(propertyResponse(entry, href, properties))
                children.forEach { child ->
                    val childHref = href.trimEnd('/') + encodeSegment(child.name) + if (child.isDirectory) "/" else ""
                    out.writeText(propertyResponse(child, childHref, properties))
                }
                out.writeText("</multistatus>")
            }
            "GET", "HEAD" -> serveFile(entry, request, out)
        }
    }

    private fun authenticated(header: String?): Boolean {
        if (header == null || !header.startsWith("Basic ", ignoreCase = true)) return false
        val supplied = runCatching { Base64.decode(header.substringAfter(' ').trim()) }.getOrNull() ?: return false
        return MessageDigest.isEqual(credential, supplied)
    }

    private fun serveFile(file: File, request: Request, out: OutputStream) {
        if (file.isDirectory) return reply(out, "200 OK", headers = mapOf("Last-Modified" to httpDate(file.lastModified())))
        val content = try {
            RandomAccessFile(file, "r")
        } catch (_: java.io.FileNotFoundException) {
            return reply(out, "404 Not Found")
        }
        content.use { source ->
            val length = source.length()
            val rawRange = request.headers["range"]?.takeIf {
                request.method == "GET" && it.startsWith("bytes=") && ',' !in it && "if-range" !in request.headers
            }
            val range = rawRange?.let { byteRange(it, length) }
            if (rawRange != null && range == null) {
                return reply(out, "416 Range Not Satisfiable", headers = mapOf("Content-Range" to "bytes */$length"))
            }
            val start = range?.first ?: 0
            val count = range?.let { it.last - it.first + 1 } ?: length
            val responseHeaders = mutableMapOf(
                "Content-Type" to "application/octet-stream",
                "Content-Length" to count.toString(),
                "Accept-Ranges" to "bytes",
                "Last-Modified" to httpDate(file.lastModified()),
            )
            if (range != null) responseHeaders["Content-Range"] = "bytes ${range.first}-${range.last}/$length"
            headers(out, if (range == null) "200 OK" else "206 Partial Content", responseHeaders)
            if (request.method == "HEAD") return
            source.seek(start)
            val buffer = ByteArray(128 * 1024)
            var remaining = count
            while (remaining > 0) {
                val read = source.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (read < 0) break
                out.write(buffer, 0, read)
                remaining -= read
            }
        }
    }

    private fun byteRange(header: String, length: Long): LongRange? {
        val spec = header.removePrefix("bytes=")
        val (first, last) = spec.split('-', limit = 2).takeIf { it.size == 2 } ?: return null
        if (length == 0L) return null
        if (first.isEmpty()) {
            val suffix = last.toLongOrNull()?.takeIf { it > 0 } ?: return null
            return (length - suffix.coerceAtMost(length)) until length
        }
        val start = first.toLongOrNull()?.takeIf { it in 0 until length } ?: return null
        val end = if (last.isEmpty()) length - 1 else last.toLongOrNull()?.takeIf { it >= start } ?: return null
        return start..end.coerceAtMost(length - 1)
    }

    private data class Property(val namespace: String, val name: String)
    private data class Properties(val requested: List<Property>? = null, val namesOnly: Boolean = false)

    private fun readProperties(request: Request, input: InputStream): Properties? {
        if (request.headers.containsKey("transfer-encoding")) return null
        val length = request.headers["content-length"]?.let { it.toIntOrNull() ?: return null } ?: 0
        if (length !in 0..MAX_PROPERTIES_BYTES) return null
        if (length == 0) return Properties()
        val buffer = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = input.read(buffer, read, length - read)
            if (count == -1) return null
            read += count
        }
        val xml = buffer.toString(Charsets.UTF_8)
        if ("<!DOCTYPE" in xml) return null
        return runCatching {
            val builder = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            builder.setEntityResolver { _, _ -> throw SAXException("External entities are disabled") }
            val root = builder.parse(InputSource(StringReader(xml))).documentElement
            if (root.namespaceURI != DAV || root.localName != "propfind") return null
            val selector = root.childElements().firstOrNull { it.namespaceURI == DAV } ?: return null
            when (selector.localName) {
                "allprop" -> Properties()
                "propname" -> Properties(namesOnly = true)
                "prop" -> Properties(selector.childElements().map { Property(it.namespaceURI.orEmpty(), it.localName) }.distinct())
                else -> null
            }
        }.getOrNull()
    }

    private fun Element.childElements(): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

    private fun propertyResponse(file: File, href: String, properties: Properties): String = buildString {
        val values = mapOf(
            "displayname" to escapeXml(if (href == "/") "LocalSend Plus" else file.name),
            "resourcetype" to if (file.isDirectory) "<collection/>" else "",
            "getcontentlength" to if (file.isDirectory) "0" else file.length().toString(),
            "getlastmodified" to httpDate(file.lastModified()),
            "getcontenttype" to if (file.isDirectory) "httpd/unix-directory" else "application/octet-stream",
            "supportedlock" to "",
            "lockdiscovery" to "",
        )
        val requested = properties.requested ?: values.keys.map { Property(DAV, it) }
        val (known, missing) = requested.partition { it.namespace == DAV && it.name in values }
        append("<response><href>${escapeXml(href)}</href>")
        if (known.isNotEmpty() || missing.isEmpty()) {
            append("<propstat><prop>")
            known.forEach { property ->
                val value = if (properties.namesOnly) "" else values.getValue(property.name)
                append("<${property.name}>$value</${property.name}>")
            }
            append("</prop><status>HTTP/1.1 200 OK</status></propstat>")
        }
        if (missing.isNotEmpty()) {
            append("<propstat><prop>")
            missing.forEach { (namespace, name) -> append("<$name xmlns=\"${escapeXml(namespace)}\"/>") }
            append("</prop><status>HTTP/1.1 404 Not Found</status></propstat>")
        }
        append("</response>")
    }

    private data class Request(val method: String, val target: String, val headers: Map<String, String>)

    private fun readRequest(input: InputStream): Request? {
        val buffer = ByteArrayOutputStream()
        var tail = 0
        while (buffer.size() < MAX_HEADER_BYTES) {
            val byte = input.read()
            if (byte < 0) return null
            buffer.write(byte)
            tail = (tail shl 8) or byte
            if (tail == 0x0d0a0d0a) {
                val lines = buffer.toString("US-ASCII").removeSuffix("\r\n\r\n").split("\r\n")
                val first = lines.first().split(' ', limit = 3)
                if (first.size != 3 || first[2] !in setOf("HTTP/1.0", "HTTP/1.1")) return null
                val headers = mutableMapOf<String, String>()
                for (line in lines.drop(1)) {
                    val name = line.substringBefore(':').trim().lowercase(Locale.US)
                    if (':' !in line || name.isBlank() || name in headers) return null
                    headers[name] = line.substringAfter(':').trim()
                }
                return Request(first[0], first[1], headers)
            }
        }
        return null
    }

    private fun reply(out: OutputStream, status: String, headers: Map<String, String> = emptyMap(), body: ByteArray = ByteArray(0)) {
        headers(out, status, headers + ("Content-Length" to body.size.toString()))
        out.write(body)
    }

    private fun headers(out: OutputStream, status: String, headers: Map<String, String>) {
        out.writeText("HTTP/1.1 $status\r\nConnection: close\r\nCache-Control: private, no-store\r\n")
        headers.forEach { (key, value) -> out.writeText("$key: $value\r\n") }
        out.writeText("\r\n")
    }

    private fun OutputStream.writeText(value: String) = write(value.toByteArray(Charsets.UTF_8))

    private fun encodeSegment(segment: String): String = URI(null, null, "/$segment", null).toASCIIString()

    private fun escapeXml(value: String): String = buildString {
        value.forEach { character ->
            when (character) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> if (character >= ' ' && character != '\uFFFE' && character != '\uFFFF') append(character)
            }
        }
    }

    private fun httpDate(millis: Long): String = httpDates.get()!!.format(Date(millis))

    private companion object {
        const val DAV = "DAV:"
        const val MAX_HEADER_BYTES = 16 * 1024
        const val MAX_PROPERTIES_BYTES = 64 * 1024
        val methods = setOf("OPTIONS", "PROPFIND", "GET", "HEAD")
        val capabilities = mapOf("DAV" to "1", "Allow" to methods.joinToString(", "), "MS-Author-Via" to "DAV")
        val xmlHeaders = mapOf("Content-Type" to "application/xml; charset=utf-8")
        val httpDates = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue() = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
            }
        }
    }
}
