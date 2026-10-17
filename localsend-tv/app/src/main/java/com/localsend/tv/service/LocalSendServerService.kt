package com.localsend.tv.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.localsend.tv.R
import com.localsend.tv.data.repository.LocalSendRepository
import com.localsend.tv.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import javax.inject.Inject

@AndroidEntryPoint
class LocalSendServerService : Service() {

    @Inject lateinit var repository: LocalSendRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var announceJob: Job? = null

    companion object {
        private const val TAG = "LocalSendService"
        const val CHANNEL_ID = "localsend_service"
        const val CHANNEL_NAME = "LocalSend TV Service"
        const val NOTIF_ID = 1001
        const val INCOMING_NOTIF_ID = 1002
        private const val ANNOUNCE_INTERVAL_MS = 5000L

        fun start(context: Context) {
            val intent = Intent(context, LocalSendServerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LocalSendServerService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIF_ID, buildServiceNotification())
        repository.startListening()

        // Announce our presence periodically
        announceJob = scope.launch {
            while (isActive) {
                if (repository.isNetworkAvailable()) {
                    repository.announce()
                }
                delay(ANNOUNCE_INTERVAL_MS)
            }
        }

        // Listen for incoming transfers and post notifications
        scope.launch {
            repository.incomingRequest.collect { session ->
                postIncomingNotification(session.senderAlias, session.fileCount)
            }
        }

        Log.i(TAG, "LocalSend TV service started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) =
        START_STICKY

    override fun onDestroy() {
        super.onDestroy()
        announceJob?.cancel()
        scope.cancel()
        repository.stopListening()
        Log.i(TAG, "LocalSend TV service stopped")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "LocalSend TV is listening for file transfers"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildServiceNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("LocalSend TV")
            .setContentText("Ready to receive files")
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun postIncomingNotification(senderAlias: String, fileCount: Int) {
        val openIntent = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                action = "com.localsend.tv.INCOMING"
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Incoming Transfer")
            .setContentText("$senderAlias wants to send $fileCount file${if (fileCount != 1) "s" else ""}")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(INCOMING_NOTIF_ID, notification)
    }
}
