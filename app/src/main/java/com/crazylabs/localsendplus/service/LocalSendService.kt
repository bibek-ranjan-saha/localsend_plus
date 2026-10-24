package com.crazylabs.localsendplus.service

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.TileService
import android.util.Log
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.notification.NotificationHelper
import com.crazylabs.localsendplus.tile.LocalSendTileService
import com.crazylabs.localsendplus.tile.SendTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Foreground service that keeps the device discoverable and hosts the LocalSend
 * receive server for as long as the user wants it running.
 *
 * Responsibilities:
 * - Promote itself to the foreground (survives TV idle/backgrounding)
 * - Start/stop the HTTP server and UDP discovery via [LocalSendCore]
 * - Handle Accept/Reject/Cancel actions coming from notifications
 * - Publish a live active-transfer count for the Quick Settings tile
 *
 * The service holds no file buffers itself — all transfers run inside the
 * server/manager objects, which is what keeps memory flat during big uploads.
 */
class LocalSendService : Service() {

    companion object {
        private const val TAG = "LocalSendService"

        /** Safe to read from any thread / tile / widget. */
        val isRunning = AtomicBoolean(false)
        val activeTransferCount = AtomicInteger(0)

        /**
         * Compose-observable mirrors of the two atomics above. The atomics stay
         * for the tile/AppFunction paths, which are not coroutine-based; these
         * flows let the UI react instantly instead of polling.
         */
        val runningFlow = MutableStateFlow(false)
        val activeTransfersFlow = MutableStateFlow(0)

        private const val ACTION_START = "START"

        const val ACTION_ACCEPT_SESSION = "ACCEPT_SESSION"
        const val ACTION_REJECT_SESSION = "REJECT_SESSION"
        const val ACTION_CANCEL_SESSION = "CANCEL_SESSION"
        const val EXTRA_SESSION_ID = "session_id"

        fun start(context: Context) {
            context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("receive_enabled", true).apply()
            sendAction(context, ACTION_START)
        }

        fun stop(context: Context) {
            context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("receive_enabled", false).apply()
            context.stopService(Intent(context, LocalSendService::class.java))
        }

        fun acceptSession(context: Context, sessionId: String) =
            sendAction(context, ACTION_ACCEPT_SESSION, sessionId)

        fun rejectSession(context: Context, sessionId: String) =
            sendAction(context, ACTION_REJECT_SESSION, sessionId)

        fun cancelSession(context: Context, sessionId: String) =
            sendAction(context, ACTION_CANCEL_SESSION, sessionId)

        private fun sendAction(context: Context, action: String, sessionId: String? = null) {
            val intent = Intent(context, LocalSendService::class.java).setAction(action)
            if (sessionId != null) intent.putExtra(EXTRA_SESSION_ID, sessionId)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        // Promote immediately. On Android 8+ the system gives a
        // startForegroundService() caller only a few seconds before it kills
        // the process, and cold-starting the LocalSend core on a TV can easily
        // take longer than that on a debug build or a slow box.
        startForeground(
            NotificationHelper.NOTIF_ID_SERVICE,
            NotificationHelper.buildServiceNotification(this),
        )
        LocalSendCore.init(applicationContext)
        LocalSendCore.start()
        observeActiveTransfers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NotificationHelper.NOTIF_ID_SERVICE,
            NotificationHelper.buildServiceNotification(this),
        )
        isRunning.set(true)
        runningFlow.value = true
        requestTileRefresh()

        when (intent?.action) {
            ACTION_ACCEPT_SESSION -> intent.getStringExtra(EXTRA_SESSION_ID)
                ?.let { LocalSendCore.receive.approve(it) }
            ACTION_REJECT_SESSION -> intent.getStringExtra(EXTRA_SESSION_ID)
                ?.let { LocalSendCore.receive.reject(it) }
            ACTION_CANCEL_SESSION -> intent.getStringExtra(EXTRA_SESSION_ID)
                ?.let { LocalSendCore.receive.cancel(it) }
        }

        return START_STICKY // restart if killed — critical for an always-on receiver
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning.set(false)
        activeTransferCount.set(0)
        runningFlow.value = false
        activeTransfersFlow.value = 0
        LocalSendCore.stop()
        scope.cancel()
        requestTileRefresh()
        Log.i(TAG, "service stopped")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun observeActiveTransfers() {
        scope.launch {
            LocalSendCore.receive.sessionFlow.collectLatest { sessions ->
                val active = sessions.count {
                    it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PENDING
                }
                if (activeTransferCount.getAndSet(active) != active) {
                    activeTransfersFlow.value = active
                    requestTileRefresh()
                }
            }
        }
    }

    /**
     * Asks Quick Settings to re-bind our tiles so they show the current state.
     * Cheap and safe to call repeatedly — a no-op when no tile is present.
     */
    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this, ComponentName(this, LocalSendTileService::class.java)
            )
            TileService.requestListeningState(
                this, ComponentName(this, SendTileService::class.java)
            )
        }
    }
}
