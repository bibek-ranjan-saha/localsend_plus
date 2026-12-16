package com.crazylabs.localsendplus.data.network

import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.squareup.moshi.JsonAdapter
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

/** Checks whether [host] is a literal RFC1918 / link-local IP on the local network. */
internal fun isPrivateLanIp(host: String): Boolean {
    val clean = host.trim().substringBefore('%')
    if (clean.isEmpty()) return false
    val isLiteral = clean.all { it in '0'..'9' || it == '.' } || (':' in clean && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' })
    if (!isLiteral) return false
    val addr = runCatching { InetAddress.getByName(clean) }.getOrNull() ?: return false
    return addr.isSiteLocalAddress || addr.isLinkLocalAddress
}

/**
 * TLS support scoped exclusively to private LAN IP transfers and discovery.
 * Official LocalSend v2 defaults to ephemeral self-signed HTTPS certificates on port 53317.
 */
internal object LanTlsSupport {

    private val lanTrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
            throw CertificateException("Client certificates are not accepted")

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            if (chain.isNullOrEmpty()) throw CertificateException("Missing peer certificate")
            val leaf = chain[0]
            if (leaf.publicKey.encoded.isEmpty()) throw CertificateException("Invalid peer key")
            // LocalSend peers present a self-signed ephemeral cert generated per install;
            // avoid checkValidity() so offline Android TVs without NTP sync still connect.
            if (chain.size == 1) leaf.verify(leaf.publicKey)
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val lanHostnameVerifier = HostnameVerifier { hostname, _ -> isPrivateLanIp(hostname) }

    val socketFactory: SSLSocketFactory by lazy {
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(lanTrustManager), SecureRandom())
        }.socketFactory
    }

    fun applyTo(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        builder.sslSocketFactory(socketFactory, lanTrustManager).hostnameVerifier(lanHostnameVerifier)

    fun probeDeviceInfo(ip: String, port: Int, timeoutMs: Int, maxBytes: Int, adapter: JsonAdapter<DeviceInfo>): DeviceInfo? {
        if (!isPrivateLanIp(ip)) return null
        val (httpsInfo, timedOut) = fetchInfo("https", ip, port, "/api/localsend/v2/info", timeoutMs, maxBytes, adapter)
        if (httpsInfo != null) return httpsInfo
        if (timedOut) return null
        return fetchInfo("http", ip, port, "/api/localsend/v2/info", timeoutMs, maxBytes, adapter).first
            ?: fetchInfo("http", ip, port, "/api/localsend/v1/info", timeoutMs, maxBytes, adapter).first
            ?: fetchInfo("https", ip, port, "/api/localsend/v1/info", timeoutMs, maxBytes, adapter).first
    }

    private fun fetchInfo(
        scheme: String,
        ip: String,
        port: Int,
        path: String,
        timeoutMs: Int,
        maxBytes: Int,
        adapter: JsonAdapter<DeviceInfo>,
    ): Pair<DeviceInfo?, Boolean> {
        var conn: HttpURLConnection? = null
        return try {
            val c = (URL("$scheme://$ip:$port$path").openConnection() as HttpURLConnection).apply {
                if (this is HttpsURLConnection) {
                    sslSocketFactory = socketFactory
                    hostnameVerifier = lanHostnameVerifier
                }
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
            }
            conn = c
            if (c.responseCode != 200) return null to false
            val body = c.inputStream.use { ins ->
                val buf = ByteArray(maxBytes + 1)
                var total = 0
                while (total < buf.size) {
                    val r = ins.read(buf, total, buf.size - total)
                    if (r == -1) break
                    total += r
                }
                if (total > maxBytes) return null to false
                String(buf, 0, total, Charsets.UTF_8)
            }
            adapter.fromJson(body) to false
        } catch (_: SocketTimeoutException) {
            null to true
        } catch (_: SSLException) {
            null to false
        } catch (_: Exception) {
            null to false
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
