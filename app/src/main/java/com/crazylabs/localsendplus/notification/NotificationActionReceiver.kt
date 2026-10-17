package com.crazylabs.localsendplus.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.crazylabs.localsendplus.service.LocalSendService

/**
 * Turns Accept / Reject / Cancel taps on a transfer notification into service
 * actions, so a transfer can be handled from the notification shade without
 * opening the app.
 *
 * No heavy work happens here — the receiver only forwards a small intent.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getStringExtra(NotificationHelper.EXTRA_SESSION_ID) ?: return
        val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIF_ID, -1)

        when (intent.action) {
            NotificationHelper.ACTION_ACCEPT -> {
                Log.d(TAG, "accept $sessionId")
                LocalSendService.acceptSession(context, sessionId)
                cancelIfKnown(context, notifId, NotificationHelper.NOTIF_ID_INCOMING_BASE)
            }
            NotificationHelper.ACTION_REJECT -> {
                Log.d(TAG, "reject $sessionId")
                LocalSendService.rejectSession(context, sessionId)
                cancelIfKnown(context, notifId, NotificationHelper.NOTIF_ID_INCOMING_BASE)
            }
            NotificationHelper.ACTION_CANCEL -> {
                Log.d(TAG, "cancel $sessionId")
                LocalSendService.cancelSession(context, sessionId)
                cancelIfKnown(context, notifId, NotificationHelper.NOTIF_ID_PROGRESS_BASE)
            }
        }
    }

    private fun cancelIfKnown(context: Context, notifId: Int, fallback: Int) {
        NotificationHelper.cancel(context, if (notifId >= 0) notifId else fallback)
    }

    private companion object {
        const val TAG = "NotifReceiver"
    }
}
