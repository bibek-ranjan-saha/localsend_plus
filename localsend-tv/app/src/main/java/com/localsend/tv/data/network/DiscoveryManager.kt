package com.localsend.tv.data.network

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.localsend.tv.data.model.DeviceInfo
import com.localsend.tv.data.model.Peer
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.MulticastSocket
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiscoveryManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val moshi: Moshi
) {
    companion object {
        private const val TAG = "DiscoveryManager"
        const val MULTICAST_GROUP = "224.0.0.167"
        const val PORT = 53317
        private const val BUFFER_SIZE = 4096
    }

    private val _peerFlow = MutableSharedFlow<Peer>(replay = 0, extraBufferCapacity = 64)
    val peerFlow: SharedFlow<Peer> = _peerFlow

    private var multicastSocket: MulticastSocket? = null
    private var sendSocket: DatagramSocket? = null
    private val isRunning = AtomicBoolean(false)
    private var wifiLock: WifiManager.MulticastLock? = null
    private val adapter = moshi.adapter(DeviceInfo::class.java)

    /**
     * Acquire multicast lock (required on Android to actually receive multicast packets).
     * Critical for TV devices - without this, no packets arrive.
     */
    fun acquireMulticastLock() {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifiLock = wifiManager?.createMulticastLock("LocalSendTvDiscovery")?.apply {
            setReferenceCounted(true)
            acquire()
        }
        Log.d(TAG, "Multicast lock acquired: ${wifiLock?.isHeld}")
    }

    fun releaseMulticastLock() {
        wifiLock?.let { if (it.isHeld) it.release() }
    }

    /**
     * Start listening for multicast UDP announcements from other LocalSend devices.
     * Runs on IO dispatcher - call from a coroutine.
     */
    suspend fun startListening() = withContext(Dispatchers.IO) {
        if (isRunning.getAndSet(true)) return@withContext
        try {
            val group = InetAddress.getByName(MULTICAST_GROUP)
            multicastSocket = MulticastSocket(PORT).apply {
                joinGroup(group)
                soTimeout = 0 // Block indefinitely
            }
            Log.i(TAG, "Multicast listener started on $MULTICAST_GROUP:$PORT")

            val buf = ByteArray(BUFFER_SIZE)
            while (isRunning.get()) {
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    multicastSocket?.receive(packet)
                    val json = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val info = try { adapter.fromJson(json) } catch (e: Exception) { null }
                    if (info != null) {
                        val peer = Peer(info = info, ip = packet.address.hostAddress ?: "")
                        _peerFlow.emit(peer)
                    }
                } catch (e: Exception) {
                    if (isRunning.get()) Log.e(TAG, "Error receiving packet", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Multicast socket error", e)
        } finally {
            isRunning.set(false)
        }
    }

    /**
     * Announce our presence to the network (called when app starts or periodically).
     */
    suspend fun announce(deviceInfo: DeviceInfo) = withContext(Dispatchers.IO) {
        try {
            val json = adapter.toJson(deviceInfo.copy(announce = true))
            val data = json.toByteArray(Charsets.UTF_8)
            val group = InetAddress.getByName(MULTICAST_GROUP)
            val packet = DatagramPacket(data, data.size, group, PORT)
            val socket = DatagramSocket()
            socket.send(packet)
            socket.close()
            Log.d(TAG, "Announced presence: $json")
        } catch (e: Exception) {
            Log.e(TAG, "Error announcing presence", e)
        }
    }

    /**
     * HTTP fallback scan: scan subnet for LocalSend devices.
     * Used when multicast is blocked by router isolation.
     */
    suspend fun scanSubnet(baseIp: String, localIp: String): List<Pair<String, DeviceInfo>> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<Pair<String, DeviceInfo>>()
            val parts = baseIp.split(".")
            if (parts.size < 3) return@withContext results
            val subnet = "${parts[0]}.${parts[1]}.${parts[2]}"

            // Limit concurrency to avoid OOM on low-end TVs
            val chunk = (1..254).toList()
            chunk.forEach { i ->
                val ip = "$subnet.$i"
                if (ip != localIp) {
                    try {
                        val url = "http://$ip:$PORT/api/localsend/v2/info"
                        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                        conn.connectTimeout = 300
                        conn.readTimeout = 300
                        conn.requestMethod = "GET"
                        val response = conn.inputStream.bufferedReader().readText()
                        conn.disconnect()
                        val info = try { adapter.fromJson(response) } catch (e: Exception) { null }
                        if (info != null) results.add(Pair(ip, info))
                    } catch (_: Exception) {}
                }
            }
            results
        }

    fun stopListening() {
        isRunning.set(false)
        try { multicastSocket?.leaveGroup(InetAddress.getByName(MULTICAST_GROUP)) } catch (_: Exception) {}
        multicastSocket?.close()
        multicastSocket = null
    }
}
