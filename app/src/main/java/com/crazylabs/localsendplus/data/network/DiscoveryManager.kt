package com.crazylabs.localsendplus.data.network

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.Peer
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * LocalSend v2 discovery.
 *
 * Two mechanisms, matching the official protocol:
 *  1. UDP multicast to 224.0.0.167:53317 — fast, used by every LocalSend client.
 *  2. HTTP subnet scan of `/api/localsend/v2/info` — fallback for networks that
 *     block multicast (AP isolation, some hotels/routers).
 *
 * Peers are kept in a [StateFlow] and expire 15 s after their last announcement,
 * so the UI naturally reflects devices that leave the network.
 */
class DiscoveryManager(
    private val moshi: Moshi,
    private val deviceInfoProvider: () -> DeviceInfo,
    private val context: Context? = null,
) {
    companion object {
        private const val TAG = "DiscoveryManager"
        const val MULTICAST_GROUP = "224.0.0.167"
        const val PORT = DeviceInfo.DEFAULT_PORT
        private const val ANNOUNCE_INTERVAL_MS = 5_000L
        private const val PEER_TIMEOUT_MS = 15_000L
        private const val MAX_UDP = 4096
        private const val MAX_PEERS = 128
        private const val MAX_INFO_BYTES = 16 * 1024
        private const val SCAN_PARALLELISM = 12
        private const val SCAN_TIMEOUT_MS = 350
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)

    private val peerMap = ConcurrentHashMap<String, Peer>()
    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private var multicastSocket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var listenJob: Job? = null
    private var announceJob: Job? = null
    private var pruneJob: Job? = null

    private val deviceAdapter = moshi.adapter(DeviceInfo::class.java)

    fun start() {
        if (!running.getAndSet(true)) {
            acquireMulticastLock()
            listenJob = scope.launch { listenLoop() }
            announceJob = scope.launch { announceLoop() }
            pruneJob = scope.launch { pruneLoop() }
        }
    }

    fun stop() {
        running.set(false)
        listenJob?.cancel(); announceJob?.cancel(); pruneJob?.cancel()
        try { multicastSocket?.close() } catch (_: Exception) {}
        multicastSocket = null
        releaseMulticastLock()
        peerMap.clear()
        _peers.value = emptyList()
    }

    /**
     * The Wi-Fi stack filters multicast frames unless a lock is held — without
     * it, discovery silently stops the moment the screen sleeps on most TVs
     * and phones, and announces never arrive. The permission is install-time,
     * so this needs no prompt.
     */
    private fun acquireMulticastLock() {
        val wifi = context?.applicationContext
            ?.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        runCatching {
            if (multicastLock?.isHeld == true) return
            multicastLock = wifi.createMulticastLock("localsend-discovery").apply {
                setReferenceCounted(false)
                acquire()
            }
            Log.i(TAG, "multicast lock held")
        }.onFailure { Log.w(TAG, "multicast lock unavailable: ${it.message}") }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    fun destroy() = scope.cancel()

    // ── Multicast ─────────────────────────────────────────────────────────────

    private suspend fun listenLoop() {
        try {
            val group = InetAddress.getByName(MULTICAST_GROUP)
            // Bind explicitly so SO_REUSEADDR is set *before* the port is taken;
            // setting it after MulticastSocket(port) would be too late.
            val socket = MulticastSocket(null).apply {
                reuseAddress = true
                bind(java.net.InetSocketAddress(PORT))
                joinGroup(group)
                soTimeout = 2_000
            }
            multicastSocket = socket
            Log.i(TAG, "multicast listener up on $MULTICAST_GROUP:$PORT")

            val buffer = ByteArray(MAX_UDP)
            while (running.get() && scope.isActive) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: java.net.SocketTimeoutException) {
                    continue // lets us observe cancellation
                }
                val json = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val info = try { deviceAdapter.fromJson(json) } catch (_: Exception) { null } ?: continue
                if (info.fingerprint == deviceInfoProvider().fingerprint) continue // ignore self
                record(info, packet.address?.hostAddress.orEmpty())
            }
        } catch (e: Exception) {
            if (running.get()) Log.e(TAG, "listen loop ended", e)
        }
    }

    private suspend fun announceLoop() {
        while (running.get() && scope.isActive) {
            sendAnnouncement()
            delay(ANNOUNCE_INTERVAL_MS)
        }
    }

    private suspend fun sendAnnouncement() = withContext(Dispatchers.IO) {
        try {
            val info = deviceInfoProvider().copy(announce = true)
            val bytes = deviceAdapter.toJson(info).toByteArray(Charsets.UTF_8)
            val group = InetAddress.getByName(MULTICAST_GROUP)
            DatagramSocket().use { socket ->
                socket.send(DatagramPacket(bytes, bytes.size, group, PORT))
            }
        } catch (e: Exception) {
            Log.w(TAG, "announce failed: ${e.message}")
        }
    }

    private suspend fun pruneLoop() {
        while (running.get() && scope.isActive) {
            delay(3_000)
            val cutoff = System.currentTimeMillis() - PEER_TIMEOUT_MS
            val removed = peerMap.entries.removeIf { it.value.lastSeen < cutoff }
            if (removed) publish()
        }
    }

    private fun record(info: DeviceInfo, ip: String) {
        if (ip.isEmpty() || info.fingerprint.isBlank() || info.fingerprint.length > 128) return
        val addr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return
        if (!addr.isSiteLocalAddress && !addr.isLinkLocalAddress) return
        if (peerMap.size >= MAX_PEERS && !peerMap.containsKey(info.fingerprint)) return
        val safeAlias = info.alias.replace(Regex("[\\u0000-\\u001f]"), "").trim().take(64).ifBlank { ip }
        val safePort = if (info.port in 1024..65535) info.port else PORT
        peerMap[info.fingerprint] = Peer(info = info.copy(alias = safeAlias, port = safePort), ip = ip)
        publish()
    }

    private fun publish() {
        _peers.value = peerMap.values.sortedBy { it.info.alias.lowercase() }
    }

    // ── HTTP subnet scan (multicast fallback) ─────────────────────────────────

    /**
     * Scans the local /24 for LocalSend devices. Returns the number found.
     * Bounded concurrency keeps CPU/RAM sane on cheap TV boxes.
     */
    suspend fun scanSubnet(): Int = withContext(Dispatchers.IO) {
        val localIp = localIpv4() ?: return@withContext 0
        val prefix = localIp.substringBeforeLast('.', "")
        if (prefix.isEmpty()) return@withContext 0

        val semaphore = Semaphore(SCAN_PARALLELISM)
        val found = java.util.concurrent.atomic.AtomicInteger(0)
        coroutineScope {
            for (host in 1..254) {
                launch {
                    semaphore.withPermit {
                        val ip = "$prefix.$host"
                        if (ip == localIp) return@withPermit
                        probeHost(ip)?.let { info ->
                            if (info.fingerprint != deviceInfoProvider().fingerprint) {
                                record(info, ip)
                                found.incrementAndGet()
                            }
                        }
                    }
                }
            }
        }
        found.get()
    }

    private fun probeHost(ip: String): DeviceInfo? {
        var conn: java.net.HttpURLConnection? = null
        return try {
            val c = (java.net.URL("http://$ip:$PORT/api/localsend/v2/info").openConnection()
                as java.net.HttpURLConnection).apply {
                connectTimeout = SCAN_TIMEOUT_MS
                readTimeout = SCAN_TIMEOUT_MS
                requestMethod = "GET"
            }
            conn = c
            if (c.responseCode != 200) return null
            val body = c.inputStream.use { ins ->
                val buf = ByteArray(MAX_INFO_BYTES + 1)
                var total = 0
                while (total < buf.size) {
                    val r = ins.read(buf, total, buf.size - total)
                    if (r == -1) break
                    total += r
                }
                if (total > MAX_INFO_BYTES) return null
                String(buf, 0, total, Charsets.UTF_8)
            }
            deviceAdapter.fromJson(body)
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun localIpv4(): String? {
        try {
            for (nif in NetworkInterface.getNetworkInterfaces()) {
                if (!nif.isUp || nif.isLoopback) continue
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
        } catch (_: IOException) {
        }
        return null
    }
}
