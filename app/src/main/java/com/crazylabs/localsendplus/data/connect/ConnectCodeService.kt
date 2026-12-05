package com.crazylabs.localsendplus.data.connect

import android.util.Log
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.data.model.DeviceInfo
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.network.LocalSendClient
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Date

/** A share code this device has published, and when it stops working. */
data class ConnectCode(
    val code: String,
    val expiresAtMillis: Long,
    val addresses: List<String>,
) {
    /** "K7QF3M" -> "K7Q F3M": easier to read out loud and to type. */
    val display: String get() = ConnectCodes.format(code)
}

/** Why a code could not be published or resolved. Mapped to strings by the UI. */
sealed class ConnectCodeException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Firebase is unreachable (offline, blocked network, not configured). */
    class Offline(cause: Throwable? = null) : ConnectCodeException("Firebase unreachable", cause)
    /** The code was mistyped or never existed. */
    class NotFound : ConnectCodeException("Code not found")
    /** The code existed but its time ran out. */
    class Expired : ConnectCodeException("Code expired")
    /** The record was found but none of its addresses answered. */
    class Unreachable : ConnectCodeException("Device unreachable")
    /** This device has no address another device could connect to. */
    class NoAddress : ConnectCodeException("No local address")
}

/** Pure helpers for the code format, kept separate so they are trivial to test. */
object ConnectCodes {
    /** No 0/O, 1/I/L: every character is unambiguous on a TV and on a phone keyboard. */
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    fun generate(random: SecureRandom): String =
        buildString(LENGTH) { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** Uppercases and strips the spaces/dashes the user may type. */
    fun normalize(input: String): String =
        input.uppercase().filter { it.isLetterOrDigit() }.take(LENGTH)

    fun isComplete(normalized: String): Boolean =
        normalized.length == LENGTH && normalized.all { it in ALPHABET }

    fun format(code: String): String =
        if (code.length == LENGTH) code.substring(0, 3) + " " + code.substring(3) else code
}

/**
 * Exchanges *connection details only* through Firebase, so two devices can find
 * each other without multicast discovery.
 *
 * The device that shows a code writes one short-lived Firestore document:
 * `connect_codes/{code}` = its alias, fingerprint, port and the IP addresses it
 * is listening on. The device that enters the code reads that document, probes
 * each address directly, and from then on everything — the LocalSend handshake
 * and every file byte — travels straight between the two devices. Firebase
 * never sees a file name, a file, or anything after the lookup.
 *
 * Records expire after [CODE_LIFETIME_MS] (enforced by the reader and by a
 * Firestore TTL policy on `expiresAt`) and are deleted as soon as the showing
 * device closes its code screen. See `firestore.rules` for the access rules.
 */
class ConnectCodeService(
    private val settings: SettingsStore,
    private val client: LocalSendClient,
) {
    companion object {
        private const val TAG = "ConnectCode"
        const val COLLECTION = "connect_codes"
        const val CODE_LIFETIME_MS = 10 * 60 * 1000L
        private const val PROBE_TIMEOUT_MS = 2_500L
        private const val MAX_PUBLISH_ATTEMPTS = 5
    }

    private val random = SecureRandom()
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    /** Anonymous sign-in: no account for the user, but rules can tell owners apart. */
    private suspend fun ensureSignedIn(): String {
        auth.currentUser?.uid?.let { return it }
        return try {
            auth.signInAnonymously().await().user?.uid ?: throw ConnectCodeException.Offline()
        } catch (error: ConnectCodeException) {
            throw error
        } catch (error: Exception) {
            FirebaseDiagnostics.recordException(error)
            throw ConnectCodeException.Offline(error)
        }
    }

    /**
     * Publishes a fresh code that points at this device. The receiver (the
     * LocalSend HTTP server) must already be running so the other side can
     * reach it the moment it reads the record.
     */
    suspend fun publish(): ConnectCode {
        val addresses = withContext(Dispatchers.IO) { reachableAddresses() }
        if (addresses.isEmpty()) throw ConnectCodeException.NoAddress()
        val uid = ensureSignedIn()
        val info = settings.deviceInfo()
        repeat(MAX_PUBLISH_ATTEMPTS) {
            val code = ConnectCodes.generate(random)
            val expiresAt = System.currentTimeMillis() + CODE_LIFETIME_MS
            val record = hashMapOf<String, Any>(
                "owner" to uid,
                "alias" to info.alias,
                "fingerprint" to info.fingerprint,
                "deviceType" to info.deviceType,
                "deviceModel" to (info.deviceModel ?: ""),
                "port" to info.port,
                "protocol" to info.protocol,
                "addresses" to addresses,
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to Timestamp(Date(expiresAt)),
            )
            try {
                // Rules only allow *creating* a document that does not exist,
                // so a collision with someone else's live code is rejected
                // instead of overwriting it; we just roll another code.
                firestore.collection(COLLECTION).document(code).set(record).await()
                return ConnectCode(code, expiresAt, addresses)
            } catch (error: FirebaseFirestoreException) {
                if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    FirebaseDiagnostics.recordException(error)
                    throw ConnectCodeException.Offline(error)
                }
                Log.w(TAG, "code collision or rejected write, retrying")
            } catch (error: Exception) {
                FirebaseDiagnostics.recordException(error)
                throw ConnectCodeException.Offline(error)
            }
        }
        throw ConnectCodeException.Offline()
    }

    /** Deletes a code this device published. Best effort: TTL cleans up the rest. */
    suspend fun revoke(code: String) {
        runCatching { firestore.collection(COLLECTION).document(code).delete().await() }
            .onFailure { Log.w(TAG, "revoke failed", it) }
    }

    /**
     * Looks up [rawCode] and returns the device it points at, after confirming
     * that device answers on one of its advertised addresses and is the same
     * device (matching fingerprint) that published the code.
     */
    suspend fun resolve(rawCode: String): Peer {
        val code = ConnectCodes.normalize(rawCode)
        if (!ConnectCodes.isComplete(code)) throw ConnectCodeException.NotFound()
        ensureSignedIn()
        val snapshot = try {
            firestore.collection(COLLECTION).document(code).get().await()
        } catch (error: FirebaseFirestoreException) {
            // Rules deny reading expired records, which surfaces as PERMISSION_DENIED.
            if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw ConnectCodeException.Expired()
            }
            throw ConnectCodeException.Offline(error)
        } catch (error: Exception) {
            throw ConnectCodeException.Offline(error)
        }
        if (!snapshot.exists()) throw ConnectCodeException.NotFound()
        val expiresAt = snapshot.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
        if (expiresAt < System.currentTimeMillis()) throw ConnectCodeException.Expired()

        val fingerprint = snapshot.getString("fingerprint").orEmpty()
        val port = snapshot.getLong("port")?.toInt() ?: DeviceInfo.DEFAULT_PORT
        @Suppress("UNCHECKED_CAST")
        val addresses = (snapshot.get("addresses") as? List<Any?>)
            ?.mapNotNull { it as? String }
            ?.filter(::isPlausibleAddress)
            .orEmpty()
        if (fingerprint == settings.fingerprint) {
            // Entering your own code would just send files to yourself.
            throw ConnectCodeException.NotFound()
        }

        // Probe every advertised address at once and take the first device
        // that answers with the fingerprint from the record. IPv4 LAN
        // addresses usually win; a global IPv6 address can work across networks.
        val match = coroutineScope {
            addresses.map { ip ->
                async(Dispatchers.IO) {
                    client.fetchInfo(ip, port, PROBE_TIMEOUT_MS)
                        ?.takeIf { it.fingerprint == fingerprint }
                        ?.let { ip to it }
                }
            }.awaitAll().firstOrNull { it != null }
        } ?: throw ConnectCodeException.Unreachable()

        val (ip, info) = match
        return Peer(info = info.copy(port = port), ip = ip)
    }

    /**
     * Addresses another device could use to reach this one: private and
     * public IPv4, plus global/unique-local IPv6 (often reachable without NAT).
     * Loopback, link-local and virtual interfaces are left out.
     */
    private fun reachableAddresses(): List<String> {
        val v4 = ArrayList<String>()
        val v6 = ArrayList<String>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }
            .getOrNull().orEmpty()
        for (nic in interfaces) {
            val usable = runCatching { nic.isUp && !nic.isLoopback && !nic.isVirtual }.getOrDefault(false)
            if (!usable) continue
            // Mobile-data and VPN tunnels can't accept inbound LAN connections.
            val name = nic.name.lowercase()
            if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun") ||
                name.startsWith("dummy") || name.startsWith("p2p")
            ) continue
            for (address in nic.inetAddresses.toList()) {
                if (address.isLoopbackAddress || address.isLinkLocalAddress || address.isAnyLocalAddress) continue
                when (address) {
                    is Inet4Address -> address.hostAddress?.let(v4::add)
                    is Inet6Address -> if (!address.isSiteLocalAddress) {
                        address.hostAddress?.substringBefore('%')?.let(v6::add)
                    }
                }
            }
        }
        // Private LAN addresses first: they are by far the most likely to work.
        val sortedV4 = v4.distinct().sortedByDescending { runCatching { InetAddress.getByName(it).isSiteLocalAddress }.getOrDefault(false) }
        return (sortedV4 + v6.distinct()).take(8)
    }

    /** Never trust record contents blindly: only literal IPs, no host names or URLs. */
    private fun isPlausibleAddress(value: String): Boolean {
        if (value.isEmpty() || value.length > 45) return false
        return value.all { it.isDigit() || it == '.' || it == ':' || it in 'a'..'f' || it in 'A'..'F' }
    }
}
