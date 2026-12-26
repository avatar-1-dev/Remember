package com.avatar1dev.remember

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Handles the Decline button on the call notification.
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DECLINE) return
        val id = intent.getLongExtra(CallActivity.EXTRA_ID, 0L)
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(CallActivity.notifyId(id))
        } catch (_: Exception) {
        }
        ReminderFire.consume(context, id)
    }

    companion object {
        const val ACTION_DECLINE = "com.avatar1dev.remember.DECLINE"
    }
}
