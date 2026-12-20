package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.crazylabs.localsendplus.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLServerSocket

/** An independent, opt-in HTTPS listener bound to the phone's local Wi-Fi or Ethernet address. */
internal class FinderStorageServer(
    private val context: Context,
    private val settings: SettingsStore,
) : FinderStorageController {
    private val fileSystem = FinderFileSystem(context, settings)
    private val status = MutableStateFlow<FinderShareState>(FinderShareState.Off)
    override val state = status.asStateFlow()
    private val lock = Any()
    private var session: Session? = null
    private val workers = ThreadPoolExecutor(0, 16, 30L, TimeUnit.SECONDS, SynchronousQueue()) { work ->
        Thread(work, "finder-webdav-client").apply { isDaemon = true }
    }

    private class Session {
        var listener: SSLServerSocket? = null
        val clients = ConcurrentHashMap.newKeySet<Socket>()

        fun close() {
            runCatching { listener?.close() }
            clients.forEach { runCatching { it.close() } }
        }
    }

    override fun start() {
        if (settings.finderStorageEnabled) setEnabled(true)
    }

    override fun setEnabled(enabled: Boolean) {
        if (!enabled) {
            stop()
            return
        }
        if (!canShareWithFinder(context)) return
        val next = synchronized(lock) {
            if (session != null) return
            Session().also {
                session = it
                status.value = FinderShareState.Starting
            }
        }
        Thread({ serve(next) }, "finder-webdav-listener").apply { isDaemon = true }.start()
    }

    override fun stop() = synchronized(lock) {
        session?.close()
        session = null
        status.value = FinderShareState.Off
    }

    private fun serve(current: Session) {
        var endState: FinderShareState = FinderShareState.Failed
        try {
            val address = localAddress()
            if (address == null) {
                endState = FinderShareState.NoLocalNetwork
                return
            }
            val identity = FinderTlsIdentity.loadOrCreate(context, address)
            val password = UUID.randomUUID().toString().replace("-", "").take(20)
            val handler = FinderWebDav(password, fileSystem::open)
            val certificate = File(context.cacheDir, "LocalSend-Finder-${address.hostAddress}.cer")
            certificate.writeBytes(identity.certificate.encoded)
            val listener = synchronized(lock) {
                if (session !== current) return
                val socket = identity.serverSocketFactory.createServerSocket() as SSLServerSocket
                current.listener = socket
                socket.bind(InetSocketAddress(address, PORT))
                status.value = FinderShareState.Ready(
                    "https://${address.hostAddress}:${socket.localPort}/", password, certificate,
                )
                socket
            }

            while (!listener.isClosed) {
                val client = listener.accept()
                synchronized(lock) {
                    if (session !== current) {
                        client.close()
                        return
                    }
                    current.clients += client
                    try {
                        workers.execute {
                            try {
                                client.use {
                                    it.soTimeout = 20_000
                                    handler.handle(it.getInputStream(), it.getOutputStream())
                                }
                            } catch (_: java.io.IOException) {
                                // Finder can close a connection when ejecting or cancelling a read.
                            } finally {
                                current.clients.remove(client)
                            }
                        }
                    } catch (_: RejectedExecutionException) {
                        current.clients.remove(client)
                        client.close()
                    }
                }
            }
        } catch (error: Exception) {
            synchronized(lock) {
                if (session === current) Log.w("FinderStorageServer", "Could not serve Finder storage", error)
            }
        } finally {
            synchronized(lock) {
                current.close()
                if (session === current) {
                    session = null
                    status.value = endState
                }
            }
        }
    }

    private fun localAddress(): Inet4Address? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val network = manager.activeNetwork ?: return null
        val capabilities = manager.getNetworkCapabilities(network) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        ) return null
        return manager.getLinkProperties(network)?.linkAddresses?.asSequence()
            ?.map { it.address }?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
    }

    private companion object {
        const val PORT = 53319
    }
}
