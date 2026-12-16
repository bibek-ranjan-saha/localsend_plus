package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ActivePairingChallenge(
    val challengeId: String,
    val code: String,
    val clientName: String,
    val expiresAtEpochMs: Long,
    var attemptsRemaining: Int = 5,
)

/**
 * Manages 6-digit pairing confirmation challenges and persistent SHA-256 hashed Bearer tokens
 * for paired macOS Finder Storage clients.
 */
class FinderPairingManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val random = SecureRandom()
    private val activeChallenges = ConcurrentHashMap<String, ActivePairingChallenge>()

    private val _currentChallenge = MutableStateFlow<ActivePairingChallenge?>(null)
    val currentChallenge: StateFlow<ActivePairingChallenge?> = _currentChallenge.asStateFlow()

    private val _pairedClientCount = MutableStateFlow(loadTokenHashes().size)
    val pairedClientCount: StateFlow<Int> = _pairedClientCount.asStateFlow()

    fun startPairing(clientName: String): ActivePairingChallenge {
        val code = "%06d".format(random.nextInt(1_000_000))
        val challenge = ActivePairingChallenge(
            challengeId = UUID.randomUUID().toString(),
            code = code,
            clientName = clientName.ifBlank { "Mac" },
            expiresAtEpochMs = System.currentTimeMillis() + CHALLENGE_TTL_MS,
        )
        activeChallenges[challenge.challengeId] = challenge
        _currentChallenge.value = challenge
        return challenge
    }

    fun confirmPairing(challengeId: String, code: String, clientName: String): String? {
        val challenge = activeChallenges[challengeId] ?: return null
        if (System.currentTimeMillis() > challenge.expiresAtEpochMs) {
            activeChallenges.remove(challengeId)
            if (_currentChallenge.value?.challengeId == challengeId) _currentChallenge.value = null
            return null
        }
        if (challenge.attemptsRemaining <= 0) {
            activeChallenges.remove(challengeId)
            if (_currentChallenge.value?.challengeId == challengeId) _currentChallenge.value = null
            return null
        }

        if (!constantTimeEquals(challenge.code, code.trim())) {
            challenge.attemptsRemaining -= 1
            if (challenge.attemptsRemaining <= 0) {
                activeChallenges.remove(challengeId)
                if (_currentChallenge.value?.challengeId == challengeId) _currentChallenge.value = null
            }
            return null
        }

        activeChallenges.remove(challengeId)
        if (_currentChallenge.value?.challengeId == challengeId) _currentChallenge.value = null

        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        val rawToken = bytes.joinToString("") { "%02x".format(it) }
        val hash = sha256Hex(rawToken)

        val current = loadTokenHashes().toMutableSet()
        current.add(hash)
        prefs.edit().putStringSet(KEY_TOKEN_HASHES, current).apply()
        _pairedClientCount.value = current.size
        return rawToken
    }

    fun isAuthorized(bearerToken: String?): Boolean {
        if (bearerToken.isNullOrBlank()) return false
        val hash = sha256Hex(bearerToken.trim())
        return loadTokenHashes().contains(hash)
    }

    fun revokeAll() {
        activeChallenges.clear()
        _currentChallenge.value = null
        prefs.edit().remove(KEY_TOKEN_HASHES).apply()
        _pairedClientCount.value = 0
    }

    private fun loadTokenHashes(): Set<String> =
        prefs.getStringSet(KEY_TOKEN_HASHES, emptySet()) ?: emptySet()

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(Charsets.UTF_8)
        val bBytes = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(aBytes, bBytes)
    }

    companion object {
        private const val PREFS_NAME = "localsend_finder_pairing"
        private const val KEY_TOKEN_HASHES = "paired_token_hashes"
        private const val CHALLENGE_TTL_MS = 5 * 60_000L
    }
}
