package com.crazylabs.localsendplus.core

import android.content.Context
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.data.network.DiscoveryManager
import com.crazylabs.localsendplus.data.network.LocalSendClient
import com.crazylabs.localsendplus.data.network.LocalSendHttpServer
import com.crazylabs.localsendplus.data.transfer.ReceiveManager
import com.crazylabs.localsendplus.data.transfer.SendManager
import com.crazylabs.localsendplus.finderstorage.FinderStorageController
import com.crazylabs.localsendplus.finderstorage.createFinderStorageController
import com.squareup.moshi.Moshi
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Tiny hand-rolled service locator.
 *
 * The app has no DI framework on purpose — Hilt/Dagger add build time and a few
 * hundred KB of runtime to every install, which is wasteful for a receiver that
 * only needs one of each collaborator. Components live for the process lifetime
 * and are created once, lazily, on first [init].
 */
object LocalSendCore {

    /**
     * Process-wide background work that must outlive a screen (release of
     * native media objects, SFTP teardown, preference warm-up). UI code should
     * use this instead of running short blocking clean-up on the main thread.
     */
    val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val networkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val initialized = AtomicBoolean(false)

    lateinit var settings: SettingsStore
        private set
    lateinit var moshi: Moshi
        private set
    lateinit var client: LocalSendClient
        private set
    internal lateinit var receive: ReceiveManager
        private set
    lateinit var send: SendManager
        private set
    lateinit var discovery: DiscoveryManager
        private set
    internal lateinit var server: LocalSendHttpServer
        private set
    /** Mobile-only Mac Finder Storage; a no-op controller in the TV flavor. */
    lateinit var finderStorage: FinderStorageController
        private set

    val isReady: Boolean get() = initialized.get()

    /** Idempotent. Safe to call from Application and from the Service. */
    fun init(context: Context) {
        if (initialized.getAndSet(true)) return
        val app = context.applicationContext

        settings = SettingsStore(app)
        moshi = Moshi.Builder().build()
        client = LocalSendClient(moshi)
        discovery = DiscoveryManager(moshi, { settings.deviceInfo() }, app)
        receive = ReceiveManager(app, settings) { peer, ip -> discovery.recordFromHttp(peer, ip) }
        send = SendManager(settings, client)
        server = LocalSendHttpServer(moshi, receive)
        receive.attachServer(server)
        finderStorage = createFinderStorageController(app, settings)
    }

    /** Begin listening for incoming transfers and announcing our presence off the main thread. */
    fun start() {
        if (!initialized.get()) return
        networkScope.launch {
            server.start()
            discovery.start()
            finderStorage.start()
        }
    }

    fun refreshDiscovery() {
        networkScope.launch {
            discovery.stop()
            discovery.start()
        }
    }

    fun startFinderStorage() {
        if (!initialized.get()) return
        networkScope.launch { finderStorage.start() }
    }

    /** Mobile-only toggle for Mac Finder wireless storage server (no-op on TV). */
    fun setFinderStorageEnabled(enabled: Boolean) {
        if (!initialized.get()) return
        settings.finderStorageEnabled = enabled
        networkScope.launch {
            finderStorage.setEnabled(enabled)
        }
    }

    /** Stop receiving transfers. Finder sharing only stops on explicit app exit or its own toggle. */
    fun stop(stopFinderStorage: Boolean = false) {
        if (!initialized.get()) return
        networkScope.launch {
            if (stopFinderStorage) finderStorage.stop()
            server.stop()
            discovery.stop()
        }
    }
}
