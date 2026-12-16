package com.crazylabs.localsendplus.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.MainActivity

/**
 * Centralised notification helper.
 *
 * Design principles (production-grade):
 * - Two channels: silent foreground service + important transfers
 * - Each notification is properly tagged/cancelled on completion
 * - No hardcoded strings � all from string resources (i18n ready)
 * - Graceful API level handling for Android 5.0 (API 21) up to 16+
 * - Memory-efficient: reuse the same notification ID for progress updates
 */
object NotificationHelper {

    const val CHANNEL_SERVICE = "localsend_service"
    const val CHANNEL_TRANSFERS = "localsend_transfers"
    const val NOTIF_ID_SERVICE = 1
    const val NOTIF_ID_INCOMING_BASE = 1000
    const val NOTIF_ID_PROGRESS_BASE = 2000
    const val NOTIF_ID_RESULT_BASE = 3000

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Silent service channel (low importance � no sound, no peek)
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.notif_channel_service),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = context.getString(R.string.notif_channel_service_desc)
            setShowBadge(false)
        }

        // Transfer channel (default importance � shows in shade with sound for incoming)
        val transferChannel = NotificationChannel(
            CHANNEL_TRANSFERS,
            context.getString(R.string.notif_channel_transfers),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_transfers_desc)
            setShowBadge(true)
        }

        nm.createNotificationChannels(listOf(serviceChannel, transferChannel))
    }

    /** Persistent foreground service notification � minimal, no actions */
    fun buildServiceNotification(context: Context): Notification {
        val openIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setContentTitle(context.getString(R.string.notif_service_title))
            .setContentText(context.getString(R.string.notif_service_text))
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** Incoming transfer notification with Accept/Reject actions */
    fun showIncomingNotification(
        context: Context,
        sessionId: String,
        senderAlias: String,
        fileDescription: String,
        notifId: Int = NOTIF_ID_INCOMING_BASE
    ) {
        val acceptIntent = PendingIntent.getBroadcast(
            context, notifId,
            Intent(ACTION_ACCEPT)
                .putExtra(EXTRA_SESSION_ID, sessionId)
                .putExtra(EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val rejectIntent = PendingIntent.getBroadcast(
            context, notifId + 1,
            Intent(ACTION_REJECT)
                .putExtra(EXTRA_SESSION_ID, sessionId)
                .putExtra(EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_TRANSFERS)
            .setContentTitle(context.getString(R.string.notif_incoming_title))
            .setContentText(context.getString(R.string.notif_incoming_text, senderAlias, fileDescription))
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(android.R.drawable.ic_menu_save, context.getString(R.string.notif_action_accept), acceptIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, context.getString(R.string.notif_action_reject), rejectIntent)
            .setAutoCancel(false)
            .setTimeoutAfter(60_000L) // auto-dismiss after 60s (matches confirm dialog countdown)
            .build()

        safeNotify(context, notifId, notif)
    }

    /** Transfer progress notification � updated in place (same ID) */
    fun showProgressNotification(
        context: Context,
        senderAlias: String,
        progressPercent: Int,
        receivedBytes: String,
        totalBytes: String,
        sessionId: String,
        notifId: Int = NOTIF_ID_PROGRESS_BASE
    ) {
        val cancelIntent = PendingIntent.getBroadcast(
            context, notifId,
            Intent(ACTION_CANCEL)
                .putExtra(EXTRA_SESSION_ID, sessionId)
                .putExtra(EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_TRANSFERS)
            .setContentTitle(context.getString(R.string.notif_progress_title, senderAlias))
            .setContentText(context.getString(R.string.notif_progress_text, progressPercent, receivedBytes, totalBytes))
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, progressPercent, false)
            .setOngoing(true)
            .setSilent(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, context.getString(R.string.notif_action_cancel), cancelIntent)
            .build()

        safeNotify(context, notifId, notif)
    }

    /** Transfer complete notification */
    fun showCompleteNotification(
        context: Context,
        senderAlias: String,
        fileCount: Int,
        notifId: Int = NOTIF_ID_RESULT_BASE
    ) {
        val openIntent = PendingIntent.getActivity(
            context, notifId,
            Intent(context, MainActivity::class.java)
                .putExtra("open_files", true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_TRANSFERS)
            .setContentTitle(context.getString(R.string.notif_complete_title))
            .setContentText(context.resources.getQuantityString(R.plurals.notif_complete_text, fileCount, fileCount, senderAlias))
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_view, context.getString(R.string.notif_action_open), openIntent)
            .build()

        safeNotify(context, notifId, notif)
    }

    /** Incomplete transfer notification � important, persistent until dismissed */
    fun showIncompleteNotification(
        context: Context,
        fileName: String,
        notifId: Int = NOTIF_ID_RESULT_BASE + 1
    ) {
        val openIntent = PendingIntent.getActivity(
            context, notifId,
            Intent(context, MainActivity::class.java)
                .putExtra("open_files", true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_TRANSFERS)
            .setContentTitle(context.getString(R.string.notif_incomplete_title))
            .setContentText(context.getString(R.string.notif_incomplete_text, fileName))
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()

        safeNotify(context, notifId, notif)
    }

    fun showFailureNotification(context: Context, fileName: String, reason: String) {
        val notifId = NOTIF_ID_RESULT_BASE + 2
        val text = when {
            reason == "insufficient_storage" -> context.getString(R.string.notif_insufficient_storage_text, fileName)
            reason.startsWith("checksum_mismatch") -> context.getString(R.string.notif_checksum_failed_text, fileName)
            reason == "shared_copy_failed" -> context.getString(R.string.notif_shared_copy_failed_text, fileName)
            else -> context.getString(R.string.notif_save_failed_text, fileName)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_TRANSFERS)
            .setContentTitle(context.getString(R.string.notif_failed_title))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        safeNotify(context, notifId, notification)
    }

    fun cancel(context: Context, notifId: Int) {
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    private fun safeNotify(context: Context, id: Int, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS permission not granted on API 33+ � fail silently
        }
    }

    const val ACTION_ACCEPT = "com.crazylabs.localsendplus.ACTION_ACCEPT"
    const val ACTION_REJECT = "com.crazylabs.localsendplus.ACTION_REJECT"
    const val ACTION_CANCEL = "com.crazylabs.localsendplus.ACTION_CANCEL"
    const val EXTRA_SESSION_ID = "session_id"
    const val EXTRA_NOTIF_ID = "notif_id"
}
