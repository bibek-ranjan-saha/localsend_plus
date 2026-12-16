package com.crazylabs.localsendplus.data.network

import android.os.FileObserver
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.PrepareUploadResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class UploadResult { SUCCESS, CANCELLED, SOURCE_CHANGED, REMOTE_FAILURE }

data class PrepareOutcome(
    val response: PrepareUploadResponse,
    val protocol: String,
    val isV1: Boolean,
)

private class SourceFileChangedException(message: String) : IOException(message)
private class UploadCancelledException : IOException("Transfer cancelled")

/**
 * HTTP/HTTPS client for the *sending* side of LocalSend v1 & v2.
 *
 * Supports official LocalSend's default ephemeral HTTPS mode as well as plain HTTP,
 * streaming files straight from disk so multi-GB videos stay lightweight in RAM.
 */
class LocalSendClient(private val moshi: Moshi) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        // Writes can take a long time for big files — never time them out.
        .writeTimeout(0, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // Dedicated zero-readTimeout and LAN-TLS clients avoiding per-call builder allocation.
    private val uploadHttp = http.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()
    private val https = LanTlsSupport.applyTo(http.newBuilder()).build()
    private val uploadHttps = LanTlsSupport.applyTo(uploadHttp.newBuilder()).build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaTypeOrNull()
    private val prepareResponseAdapter = moshi.adapter(PrepareUploadResponse::class.java)
    private val v1TokenAdapter = moshi.adapter<Map<String, String>>(
        Types.newParameterizedType(Map::class.java, String::class.java, String::class.java),
    )

    private fun baseUrl(scheme: String, ip: String, port: Int, isV1: Boolean) =
        "$scheme://$ip:$port/api/localsend/${if (isV1) "v1" else "v2"}"

    /** Ask the peer to open a session, handling HTTPS/HTTP and v2/v1 fallback. Returns null when rejected/unreachable. */
    suspend fun prepareUploadWithFallback(
        ip: String,
        port: Int,
        request: PrepareUploadRequest,
        preferredProtocol: String = "http",
        version: String = DeviceInfo.PROTOCOL_VERSION,
        shouldCancel: () -> Boolean = { false },
        onCallCreated: (Call) -> Unit = {},
    ): PrepareOutcome? = withContext(Dispatchers.IO) {
        val bodyJson = moshi.adapter(PrepareUploadRequest::class.java).toJson(request)
        val primary = if (preferredProtocol.equals("https", ignoreCase = true) && isPrivateLanIp(ip)) "https" else "http"
        val secondary = if (primary == "https") "http" else "https"
        val schemes = if (isPrivateLanIp(ip)) listOf(primary, secondary) else listOf("http")

        for (scheme in schemes) {
            if (shouldCancel()) return@withContext null
            val client = if (scheme == "https") https else http
            val versions = if (version.startsWith("1.")) listOf(true, false) else listOf(false, true)
            var transportError = false
            for (v1 in versions) {
                if (shouldCancel()) return@withContext null
                val path = if (v1) "send-request" else "prepare-upload"
                val req = Request.Builder()
                    .url("${baseUrl(scheme, ip, port, v1)}/$path")
                    .post(bodyJson.toRequestBody(jsonMedia))
                    .build()
                try {
                    val call = client.newCall(req)
                    onCallCreated(call)
                    call.execute().use { resp ->
                        if (resp.isSuccessful) {
                            val raw = resp.body?.string().orEmpty()
                            val parsed = if (v1) {
                                v1TokenAdapter.fromJson(raw)?.let { PrepareUploadResponse("v1", it) }
                            } else {
                                prepareResponseAdapter.fromJson(raw)
                            }
                            if (parsed != null) return@withContext PrepareOutcome(parsed, scheme, v1)
                            return@withContext null
                        }
                        if (resp.code != 404 && resp.code != 405) return@withContext null
                    }
                } catch (_: IOException) {
                    transportError = true
                    break
                } catch (_: Exception) {
                    return@withContext null
                }
            }
            if (!transportError) return@withContext null
        }
        null
    }

    /**
     * Streams one file to an accepted session. [onProgress] receives bytes sent
     * and the total size, throttled by the caller if needed.
     */
    suspend fun uploadFile(
        ip: String,
        port: Int,
        sessionId: String,
        fileId: String,
        token: String,
        file: File,
        mimeType: String,
        protocol: String = "http",
        isV1: Boolean = false,
        shouldCancel: () -> Boolean = { false },
        onCallCreated: (Call) -> Unit = {},
        onProgress: (sent: Long, total: Long) -> Unit,
    ): UploadResult = withContext(Dispatchers.IO) {
        if (shouldCancel()) return@withContext UploadResult.CANCELLED
        if (!file.exists() || !file.isFile || !file.canRead()) return@withContext UploadResult.SOURCE_CHANGED
        var activeCall: Call? = null
        try {
            SourceFileMonitor(file).use { monitor ->
                val scheme = if (protocol == "https" && isPrivateLanIp(ip)) "https" else "http"
                val query = if (isV1) "fileId=$fileId&token=$token" else "sessionId=$sessionId&fileId=$fileId&token=$token"
                val endpoint = if (isV1) "send" else "upload"
                val url = "${baseUrl(scheme, ip, port, isV1)}/$endpoint?$query"
                val body = ProgressRequestBody(file, monitor, mimeType.toMediaTypeOrNull(), shouldCancel, onProgress)
                val httpRequest = Request.Builder().url(url).post(body).build()
                val uploadClient = if (scheme == "https") uploadHttps else uploadHttp
                // The peer may need minutes to flush, verify, and publish a large
                // file after the request body is sent. Avoid a false 30s timeout.
                val call = uploadClient.newCall(httpRequest)
                activeCall = call
                onCallCreated(call)
                val responseOk = call.execute().use { it.isSuccessful }
                if (shouldCancel()) UploadResult.CANCELLED else if (responseOk) UploadResult.SUCCESS else UploadResult.REMOTE_FAILURE
            }
        } catch (_: UploadCancelledException) {
            UploadResult.CANCELLED
        } catch (_: SourceFileChangedException) {
            UploadResult.SOURCE_CHANGED
        } catch (_: Exception) {
            when {
                shouldCancel() || activeCall?.isCanceled() == true -> UploadResult.CANCELLED
                !file.exists() -> UploadResult.SOURCE_CHANGED
                else -> UploadResult.REMOTE_FAILURE
            }
        }
    }

    suspend fun cancel(ip: String, port: Int, sessionId: String, protocol: String = "http", isV1: Boolean = false) = withContext(Dispatchers.IO) {
        runCatching {
            val scheme = if (protocol == "https" && isPrivateLanIp(ip)) "https" else "http"
            val path = if (isV1) "cancel" else "cancel?sessionId=$sessionId"
            val request = Request.Builder()
                .url("${baseUrl(scheme, ip, port, isV1)}/$path")
                .post(ByteArray(0).toRequestBody(null))
                .build()
            (if (scheme == "https") https else http).newCall(request).execute().close()
        }
    }

    /** RequestBody that reports upload progress while streaming from disk. */
    private class ProgressRequestBody(
        private val file: File,
        private val monitor: SourceFileMonitor,
        private val mediaType: MediaType?,
        private val shouldCancel: () -> Boolean,
        private val onProgress: (sent: Long, total: Long) -> Unit,
    ) : RequestBody() {
        private val total = monitor.expectedLength
        override fun contentType(): MediaType? = mediaType
        override fun contentLength(): Long = total
        override fun isOneShot(): Boolean = true

        override fun writeTo(sink: BufferedSink) {
            var sent = 0L
            var lastReportedAt = 0L
            var lastReportedBytes = -1L
            file.source().use { source ->
                val buffer = Buffer()
                while (sent < total) {
                    if (shouldCancel()) throw UploadCancelledException()
                    monitor.checkUnchanged()
                    val read = source.read(buffer, minOf(CHUNK, total - sent))
                    if (read == -1L) throw SourceFileChangedException("Source file ended before its advertised size")
                    sink.write(buffer, read)
                    sent += read
                    val now = System.currentTimeMillis()
                    if (now - lastReportedAt >= PROGRESS_INTERVAL_MS || sent >= total) {
                        onProgress(sent, total)
                        lastReportedAt = now
                        lastReportedBytes = sent
                    }
                }
            }
            monitor.checkUnchanged()
            monitor.stopWatching()
            if (lastReportedBytes != sent) onProgress(sent, total)
        }

        private companion object {
            const val CHUNK = 256L * 1024
            const val PROGRESS_INTERVAL_MS = 200L
        }
    }

    /** Watches the selected source while it's being streamed; no pre-upload copy/hash pass. */
    @Suppress("DEPRECATION")
    private class SourceFileMonitor(private val file: File) : Closeable {
        val expectedLength: Long = file.length()
        private val expectedModified = file.lastModified()
        private val changed = AtomicBoolean(false)
        @Volatile private var lastStatCheck = System.currentTimeMillis()
        private val watching = AtomicBoolean(true)
        private val observer: FileObserver

        init {
            val parent = file.parentFile ?: throw IOException("Source has no parent directory")
            observer = object : FileObserver(
                parent.absolutePath,
                CLOSE_WRITE or MODIFY or ATTRIB or DELETE or MOVED_FROM or MOVED_TO,
            ) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == file.name) changed.set(true)
                }
            }
            observer.startWatching()
            try {
                checkUnchanged(forceStat = true)
            } catch (error: Exception) {
                observer.stopWatching()
                throw error
            }
        }

        fun checkUnchanged(forceStat: Boolean = false) {
            if (!watching.get()) return
            if (changed.get()) throw SourceFileChangedException("Source file was changed during transfer")
            val now = System.currentTimeMillis()
            if (forceStat || now - lastStatCheck >= STAT_CHECK_INTERVAL_MS) {
                lastStatCheck = now
                if (!file.exists() || !file.isFile || file.length() != expectedLength ||
                    file.lastModified() != expectedModified
                ) {
                    changed.set(true)
                    throw SourceFileChangedException("Source file was removed or changed during transfer")
                }
            }
        }

        fun stopWatching() {
            if (watching.getAndSet(false)) observer.stopWatching()
        }

        override fun close() = stopWatching()

        private companion object {
            const val STAT_CHECK_INTERVAL_MS = 500L
        }
    }
}
