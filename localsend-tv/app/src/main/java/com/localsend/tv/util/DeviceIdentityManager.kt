package com.localsend.tv.util

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localsend.tv.data.model.DeviceInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.HexFormat
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "localsend_tv_prefs")

@Singleton
class DeviceIdentityManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "DeviceIdentityManager"
        private val KEY_FINGERPRINT = stringPreferencesKey("fingerprint")
        private val KEY_ALIAS = stringPreferencesKey("alias")
        private val KEY_SAVE_PATH = stringPreferencesKey("save_path")
    }

    private var _fingerprint: String = ""
    private var _alias: String = ""
    private var _savePath: String = "/sdcard/Download/LocalSend"

    val fingerprint: String get() = _fingerprint
    val alias: String get() = _alias
    val savePath: String get() = _savePath
    val localIp: String? get() = getLocalIpAddress()

    val deviceInfo: DeviceInfo get() = DeviceInfo(
        alias = _alias,
        version = "2.0",
        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
        deviceType = "tv",
        fingerprint = _fingerprint,
        port = 53317,
        protocol = "http",
        download = true
    )

    suspend fun initialize() {
        val prefs = context.dataStore.data.first()

        _fingerprint = prefs[KEY_FINGERPRINT] ?: generateFingerprint().also { fp ->
            context.dataStore.edit { it[KEY_FINGERPRINT] = fp }
        }

        _alias = prefs[KEY_ALIAS] ?: generateDefaultAlias().also { alias ->
            context.dataStore.edit { it[KEY_ALIAS] = alias }
        }

        _savePath = prefs[KEY_SAVE_PATH] ?: _savePath

        Log.i(TAG, "Identity initialized: alias=$_alias fp=${_fingerprint.take(8)}...")
    }

    suspend fun updateAlias(newAlias: String) {
        _alias = newAlias
        context.dataStore.edit { it[KEY_ALIAS] = newAlias }
    }

    suspend fun updateSavePath(path: String) {
        _savePath = path
        context.dataStore.edit { it[KEY_SAVE_PATH] = path }
    }

    private fun generateFingerprint(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun generateDefaultAlias(): String {
        val model = Build.MODEL.take(12)
        return "TV-$model"
    }

    fun getLocalIpAddress(): String? {
        return try {
            NetworkInterface.getNetworkInterfaces()?.asSequence()
                ?.filter { !it.isLoopback && it.isUp }
                ?.flatMap { it.inetAddresses.asSequence() }
                ?.filterIsInstance<Inet4Address>()
                ?.firstOrNull()
                ?.hostAddress
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get IP address", e)
            null
        }
    }
}
