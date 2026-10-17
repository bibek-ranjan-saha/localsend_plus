package com.crazylabs.localsendplus.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.crazylabs.localsendplus.MainActivity
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.service.LocalSendService
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The app's capabilities as plain functions.
 *
 * Deliberately free of UI and framework plumbing so the exact same code backs
 * the AppFunctions (Assistant), the Quick Settings tiles, and the on-screen UI.
 * One behaviour, three entry points — nothing can drift out of sync.
 */
object LocalSendActions {

    private const val TAG = "LocalSendActions"
    private const val PEER_WAIT_MS = 5_000L
    private const val MAX_LISTED_FILES = 100

    // ── Receiving ─────────────────────────────────────────────────────────────

    fun enableReceiving(context: Context): ReceivingStatus {
        LocalSendCore.init(context)
        LocalSendService.start(context)
        return ReceivingStatus(
            receiving = true,
            activeTransfers = LocalSendService.activeTransferCount.get(),
            message = "File receiving is now ON. Other devices on this Wi-Fi network " +
                "can send files to this TV.",
        )
    }

    fun disableReceiving(context: Context): ReceivingStatus {
        LocalSendCore.init(context)
        LocalSendService.stop(context)
        return ReceivingStatus(
            receiving = false,
            activeTransfers = 0,
            message = "File receiving is now OFF.",
        )
    }

    fun setReceiving(context: Context, enabled: Boolean): ReceivingStatus =
        if (enabled) enableReceiving(context) else disableReceiving(context)

    fun receivingStatus(context: Context): ReceivingStatus {
        LocalSendCore.init(context)
        val running = LocalSendService.isRunning.get()
        val active = LocalSendService.activeTransferCount.get()
        val message = when {
            !running -> "This TV is not currently accepting files."
            active > 0 -> "This TV is receiving $active transfer(s) right now."
            else -> "This TV is ready to receive files from any device on the same network."
        }
        return ReceivingStatus(running, active, message)
    }

    // ── Files ─────────────────────────────────────────────────────────────────

    fun listReceivedFiles(context: Context): ReceivedFilesResult {
        LocalSendCore.init(context)
        val dir = LocalSendCore.settings.saveDirectory
        val files = collectFiles(dir)
            .sortedByDescending { it.lastModified() }
            .take(MAX_LISTED_FILES)
            .map { ReceivedFileInfo(it.name, it.length(), it.absolutePath) }

        val message = if (files.isEmpty()) {
            "No files have been received yet."
        } else {
            "Found ${files.size} received file(s): " +
                files.joinToString(", ") { "${it.name} (${formatBytes(it.sizeBytes)})" }
        }
        return ReceivedFilesResult(files, files.size, message)
    }

    // ── Navigation ────────────────────────────────────────────────────────────

    /** Opens the file manager inside the app. */
    fun openFileManager(context: Context): ActionResult =
        launchApp(context, "files", "Opening the file manager on the TV.")

    /** Opens the send screen inside the app (pick a device, then files). */
    fun openSendScreen(context: Context): ActionResult =
        launchApp(context, "send", "Opening the send screen on the TV.")

    // ── Sending ───────────────────────────────────────────────────────────────

    /**
     * Sends a previously received file to a named device on the network without
     * opening the app. The device is matched loosely against the aliases that
     * discovery has seen (e.g. "my phone" matches "Bibek's Pixel").
     */
    suspend fun sendFileToDevice(
        context: Context,
        fileName: String,
        deviceName: String,
    ): ActionResult {
        LocalSendCore.init(context)
        LocalSendService.start(context)

        val file = findFileByName(LocalSendCore.settings.saveDirectory, fileName)
            ?: return ActionResult(
                false,
                "There is no received file matching '$fileName' on this TV.",
            )

        val peer = awaitPeer(deviceName)
            ?: return ActionResult(
                false,
                "No device matching '$deviceName' was found on the network. " +
                    "Make sure LocalSend is open on that device.",
            )

        LocalSendCore.send.send(peer, listOf(file))
        return ActionResult(
            true,
            "Sending '${file.name}' to ${peer.info.alias}.",
        )
    }

    /** Devices currently visible on the LAN, as a spoken-friendly list. */
    fun listNearbyDevices(): String {
        if (!LocalSendCore.isReady) return "The receiver is not running yet."
        val peers = LocalSendCore.discovery.peers.value
        return if (peers.isEmpty()) {
            "No devices were found on this network right now."
        } else {
            "Devices on this network: " + peers.joinToString(", ") { it.info.alias }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun launchApp(context: Context, destination: String, message: String): ActionResult {
        return try {
            val intent = Intent(context, MainActivity::class.java).apply {
                putExtra("navigate_to", destination)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, message)
        } catch (e: Exception) {
            Log.w(TAG, "could not launch app", e)
            ActionResult(false, "Could not open the app on this TV.")
        }
    }

    private suspend fun awaitPeer(deviceName: String): Peer? {
        val deadline = System.currentTimeMillis() + PEER_WAIT_MS
        val wanted = deviceName.trim().lowercase()
        while (System.currentTimeMillis() < deadline) {
            val peers = LocalSendCore.discovery.peers.value
            peers.firstOrNull { it.info.alias.lowercase().contains(wanted) }?.let { return it }
            // Also allow matching a part of the query against the alias.
            peers.firstOrNull { wanted.contains(it.info.alias.lowercase()) }?.let { return it }
            delay(300)
        }
        return LocalSendCore.discovery.peers.value
            .firstOrNull { it.info.alias.lowercase().contains(wanted) }
    }

    private fun collectFiles(dir: File): List<File> {
        if (!dir.exists()) return emptyList()
        val out = ArrayList<File>()
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty() && out.size < 500) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                when {
                    child.isDirectory -> stack.addLast(child)
                    child.name.endsWith(".localsend_tmp") -> Unit
                    else -> out.add(child)
                }
            }
        }
        return out
    }

    private fun findFileByName(dir: File, name: String): File? {
        val wanted = name.trim().lowercase()
        return collectFiles(dir).firstOrNull { it.name.lowercase() == wanted }
            ?: collectFiles(dir).firstOrNull { it.name.lowercase().contains(wanted) }
    }

    @Suppress("unused")
    private fun minutes(ms: Long) = TimeUnit.MILLISECONDS.toMinutes(ms)
}

/** Result of a receiving-state change or query. */
data class ReceivingStatus(
    val receiving: Boolean,
    val activeTransfers: Int,
    val message: String,
)

/** One received file. */
data class ReceivedFileInfo(
    val name: String,
    val sizeBytes: Long,
    val path: String,
)

/** A list of received files plus a summary. */
data class ReceivedFilesResult(
    val files: List<ReceivedFileInfo>,
    val count: Int,
    val message: String,
)

/** Generic action outcome. */
data class ActionResult(
    val success: Boolean,
    val message: String,
)
