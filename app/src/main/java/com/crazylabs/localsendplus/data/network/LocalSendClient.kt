package com.crazylabs.localsendplus.data.network

import android.os.FileObserver
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.PrepareUploadRequest
import com.crazylabs.localsendplus.data.model.PrepareUploadResponse
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

enum class UploadResult { SUCCESS, SOURCE_CHANGED, REMOTE_FAILURE }

private class SourceFileChangedException(message: String) : IOException(message)

/**
 * HTTP client for the *sending* side of LocalSend v2.
 *
 * Talks to a peer's receive endpoints over plain HTTP (the protocol's supported
 * fallback), streaming files straight from disk so a multi-GB video never has
 * to sit in RAM on a TV with little memory.
 */
class LocalSendClient(private val moshi: Moshi) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        // Writes can take a long time for big files — never time them out.
        .writeTimeout(0, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaTypeOrNull()
    private val deviceAdapter = moshi.adapter(DeviceInfo::class.java)
    private val prepareResponseAdapter = moshi.adapter(PrepareUploadResponse::class.java)

    private fun baseUrl(ip: String, port: Int): String {
        // IPv6 literals must be bracketed in a URL ("http://[2001:db8::1]:53317").
        val host = if (':' in ip && !ip.startsWith("[")) "[$ip]" else ip
        return "http://$host:$port/api/localsend/v2"
    }

    /** Best-effort liveness/info check for a peer. */
    suspend fun fetchInfo(ip: String, port: Int, timeoutMs: Long = 0L): DeviceInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url("${baseUrl(ip, port)}/info").get().build()
            val client = if (timeoutMs > 0L) {
                http.newBuilder()
                    .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .retryOnConnectionFailure(false)
                    .build()
            } else http
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                deviceAdapter.fromJson(response.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    /** Ask the peer to open a session. Returns null when rejected/unreachable. */
    suspend fun prepareUpload(
        ip: String,
        port: Int,
        request: PrepareUploadRequest,
    ): PrepareUploadResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val body = moshi.adapter(PrepareUploadRequest::class.java)
                .toJson(request).toRequestBody(jsonMedia)
            val httpRequest = Request.Builder()
                .url("${baseUrl(ip, port)}/prepare-upload")
                .post(body)
                .build()
            http.newCall(httpRequest).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                prepareResponseAdapter.fromJson(response.body?.string().orEmpty())
            }
        }.getOrNull()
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
        onProgress: (sent: Long, total: Long) -> Unit,
    ): UploadResult = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile || !file.canRead()) return@withContext UploadResult.SOURCE_CHANGED
        try {
            SourceFileMonitor(file).use { monitor ->
                val url = "${baseUrl(ip, port)}/upload" +
                    "?sessionId=$sessionId&fileId=$fileId&token=$token"
                val body = ProgressRequestBody(file, monitor, mimeType.toMediaTypeOrNull(), onProgress)
                val httpRequest = Request.Builder().url(url).post(body).build()
                // The peer may need minutes to flush, verify, and publish a large
                // file after the request body is sent. Avoid a false 30s timeout.
                val responseOk = http.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()
                    .newCall(httpRequest).execute().use { it.isSuccessful }
                if (responseOk) UploadResult.SUCCESS else UploadResult.REMOTE_FAILURE
            }
        } catch (_: SourceFileChangedException) {
            UploadResult.SOURCE_CHANGED
        } catch (_: Exception) {
            if (!file.exists()) UploadResult.SOURCE_CHANGED else UploadResult.REMOTE_FAILURE
        }
    }

    suspend fun cancel(ip: String, port: Int, sessionId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${baseUrl(ip, port)}/cancel?sessionId=$sessionId")
                .post(ByteArray(0).toRequestBody(null))
                .build()
            http.newCall(request).execute().close()
        }
    }

    /** RequestBody that reports upload progress while streaming from disk. */
    private class ProgressRequestBody(
        private val file: File,
        private val monitor: SourceFileMonitor,
        private val mediaType: MediaType?,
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
            const val CHUNK = 64L * 1024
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
