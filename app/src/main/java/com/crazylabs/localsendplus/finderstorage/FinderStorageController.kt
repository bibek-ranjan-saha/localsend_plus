package com.crazylabs.localsendplus.finderstorage

import kotlinx.coroutines.flow.StateFlow

/** A pending 6-digit pairing challenge shown in the mobile Mac Finder Storage sheet. */
data class ActivePairingChallenge(
    val challengeId: String,
    val code: String,
    val clientName: String,
    val expiresAtEpochMs: Long,
    var attemptsRemaining: Int = 5,
)

/**
 * Device-specific wiring point for the mobile-only Mac Finder Storage feature.
 *
 * The real TLS server, mDNS advertiser and pairing manager live in
 * `src/mobile`; the TV flavor only ships [NoOp] (see `src/tv`), so none of
 * those classes or their KSP models are compiled into the TV artifact.
 */
interface FinderStorageController {
    val pairedClientCount: StateFlow<Int>
    val currentChallenge: StateFlow<ActivePairingChallenge?>
    val listeningPort: Int

    /** Starts the server if the user previously left Finder storage enabled. */
    fun start()

    /** Starts or stops the server in response to the settings toggle. */
    fun setEnabled(enabled: Boolean)

    fun stop()

    fun revokeAll()
}
