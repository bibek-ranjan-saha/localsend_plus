package com.crazylabs.localsendplus.data.network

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
import java.util.concurrent.TimeUnit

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

    private fun baseUrl(ip: String, port: Int) = "http://$ip:$port/api/localsend/v2"

    /** Best-effort liveness/info check for a peer. */
    suspend fun fetchInfo(ip: String, port: Int): DeviceInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url("${baseUrl(ip, port)}/info").get().build()
            http.newCall(request).execute().use { response ->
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
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${baseUrl(ip, port)}/upload" +
                "?sessionId=$sessionId&fileId=$fileId&token=$token"
            val body = ProgressRequestBody(file, mimeType.toMediaTypeOrNull(), onProgress)
            val httpRequest = Request.Builder().url(url).post(body).build()
            http.newCall(httpRequest).execute().use { it.isSuccessful }
        }.getOrDefault(false)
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
        private val mediaType: MediaType?,
        private val onProgress: (sent: Long, total: Long) -> Unit,
    ) : RequestBody() {
        override fun contentType(): MediaType? = mediaType
        override fun contentLength(): Long = file.length()

        override fun writeTo(sink: BufferedSink) {
            val total = contentLength()
            var sent = 0L
            file.source().use { source ->
                val buffer = Buffer()
                var read: Long
                while (source.read(buffer, CHUNK).also { read = it } != -1L) {
                    sink.write(buffer, read)
                    sent += read
                    onProgress(sent, total)
                }
            }
        }

        private companion object {
            const val CHUNK = 64L * 1024
        }
    }
}
