package com.crazylabs.localsendplus.appfunctions

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.ExperimentalAppFunctionsApi
import com.crazylabs.localsendplus.core.LocalSendActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Exposes LocalSend Plus to on-device AI agents (Google Assistant and friends)
 * through the AppFunctions API, so receiving, checking status, browsing files
 * and even sending a received file can be done by voice — without opening the
 * app.
 *
 * AppFunctions require Android 16 (API 36+). On older TVs this class is never
 * loaded, so the rest of the app stays compatible down to API 23.
 *
 * KSP generates the concrete `LocalSendAppFunctionService` (declared in the
 * manifest) and the assets XML that describes these functions to the agent.
 * The KDoc on each function is what the agent reads, so it is written for a
 * non-technical listener.
 */
@RequiresApi(36)
@OptIn(ExperimentalAppFunctionsApi::class)
@AppFunctionServiceEntryPoint(
    serviceName = "LocalSendAppFunctionService",
    appFunctionXmlFileName = "localsend_app_functions",
)
abstract class BaseLocalSendAppFunctionService : AppFunctionService() {

    /**
     * Turns on file receiving so other devices on the same Wi-Fi network can
     * send files to this TV. Use when the user says something like "start
     * receiving files on the TV" or "let me send something to the TV".
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun enableReceiving(): AppReceivingStatus = withContext(Dispatchers.IO) {
        LocalSendActions.enableReceiving(applicationContext).toApp()
    }

    /**
     * Turns off file receiving so this TV stops accepting incoming files.
     * Use when the user says "stop receiving files" or "turn off file sharing".
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun disableReceiving(): AppReceivingStatus = withContext(Dispatchers.IO) {
        LocalSendActions.disableReceiving(applicationContext).toApp()
    }

    /**
     * Reports whether this TV is currently accepting files and how many
     * transfers are happening right now. Use for questions like "is the TV
     * ready to receive files?".
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getReceivingStatus(): AppReceivingStatus = withContext(Dispatchers.IO) {
        LocalSendActions.receivingStatus(applicationContext).toApp()
    }

    /**
     * Lists the files this TV has received, newest first, with their sizes.
     * Use for questions like "what files did I send to the TV?".
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listReceivedFiles(): AppReceivedFilesResult = withContext(Dispatchers.IO) {
        val result = LocalSendActions.listReceivedFiles(applicationContext)
        AppReceivedFilesResult(
            files = result.files.map { AppReceivedFile(it.name, it.sizeBytes, it.path) },
            count = result.count,
            message = result.message,
        )
    }

    /**
     * Opens the file manager on the TV so the user can browse received files.
     * Use when the user says "open the file manager" or "show me the files".
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun openFileManager(): AppActionResult = withContext(Dispatchers.IO) {
        LocalSendActions.openFileManager(applicationContext).toApp()
    }

    /**
     * Opens the send screen on the TV, where the user can choose a nearby
     * device and the files to send.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun openSendScreen(): AppActionResult = withContext(Dispatchers.IO) {
        LocalSendActions.openSendScreen(applicationContext).toApp()
    }

    /**
     * Sends an already-received file to another device on the network by name,
     * without opening the app. Use when the user says something like "send
     * holiday.mp4 to my phone".
     *
     * @param fileName The name of a received file on this TV.
     * @param deviceName The name of a device visible on the same network.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun sendFileToDevice(
        fileName: String,
        deviceName: String,
    ): AppActionResult = withContext(Dispatchers.IO) {
        LocalSendActions.sendFileToDevice(applicationContext, fileName, deviceName).toApp()
    }
}

// ── Agent-facing result types ─────────────────────────────────────────────────

/** Current receiving state of this TV. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AppReceivingStatus(
    /** True when the TV is accepting incoming files. */
    val receiving: Boolean,
    /** How many transfers are in progress right now. */
    val activeTransfers: Int,
    /** A short sentence the assistant can read aloud. */
    val message: String,
)

/** A single received file. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AppReceivedFile(
    /** File name shown to the user. */
    val name: String,
    /** File size in bytes. */
    val sizeBytes: Long,
    /** Absolute path of the file on the TV. */
    val path: String,
)

/** The files this TV has received. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AppReceivedFilesResult(
    /** The received files, newest first. */
    val files: List<AppReceivedFile>,
    /** Total number of files. */
    val count: Int,
    /** A short sentence the assistant can read aloud. */
    val message: String,
)

/** Outcome of an action the assistant requested. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AppActionResult(
    /** True when the action completed successfully. */
    val success: Boolean,
    /** A short sentence the assistant can read aloud. */
    val message: String,
)

private fun com.crazylabs.localsendplus.core.ReceivingStatus.toApp() =
    AppReceivingStatus(receiving, activeTransfers, message)

private fun com.crazylabs.localsendplus.core.ActionResult.toApp() =
    AppActionResult(success, message)
