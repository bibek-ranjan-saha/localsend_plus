package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Registers the mobile-only `_localsendfinder._tcp.` Bonjour/mDNS service so macOS Finder
 * discovers this phone without relying on IP addresses as permanent identifiers.
 */
class FinderNsdAdvertiser(private val context: Context) {
    companion object {
        private const val TAG = "FinderNsdAdvertiser"
        const val SERVICE_TYPE = "_localsendfinder._tcp."
    }

    private val nsdManager: NsdManager? =
        context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val registered = AtomicBoolean(false)
    private var registrationListener: NsdManager.RegistrationListener? = null

    fun start(
        port: Int,
        deviceId: String,
        alias: String,
        model: String,
        certSha256: String,
    ) {
        if (!FinderStorageGate.isMobileSupported(context)) return
        val mgr = nsdManager ?: return
        stop()

        val safeName = alias.replace(".", " ").trim().ifEmpty { "Android" }
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "LocalSendFinder-$safeName"
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("deviceId", deviceId)
            setAttribute("alias", alias)
            setAttribute("model", model)
            setAttribute("proto", "1")
            setAttribute("certFp", certSha256)
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                registered.set(true)
                Log.i(TAG, "Registered mDNS service ${info.serviceName} on port $port")
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                registered.set(false)
                Log.w(TAG, "mDNS registration failed: $errorCode")
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                registered.set(false)
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "mDNS unregistration failed: $errorCode")
            }
        }

        registrationListener = listener
        runCatching {
            mgr.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            Log.w(TAG, "registerService threw: ${it.message}")
        }
    }

    fun stop() {
        val listener = registrationListener ?: return
        registrationListener = null
        if (registered.getAndSet(false)) {
            runCatching { nsdManager?.unregisterService(listener) }
        }
    }
}
