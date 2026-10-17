package com.crazylabs.localsendplus.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings

/**
 * Local-network presence, in one place.
 *
 * Sending and receiving are meaningless without a Wi-Fi or Ethernet link
 * (there is no cloud fallback — everything is LAN), so the Home banner and
 * the send flow consult this instead of showing an empty device list with no
 * explanation. Uses only [ConnectivityManager], which needs the install-time
 * `ACCESS_NETWORK_STATE` permission — no runtime prompt involved.
 */
object NetworkMonitor {

    /** True when a Wi-Fi or Ethernet link is up. */
    fun hasLocalNetwork(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun openWirelessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_WIFI_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
