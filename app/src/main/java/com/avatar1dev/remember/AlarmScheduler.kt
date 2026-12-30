package com.avatar1dev.remember

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object AlarmScheduler {
    fun schedule(context: Context, r: Reminder) {
        if (!r.enabled) {
            cancel(context, r.id)
            return
        }
        val triggerAt = if (r.snoozeAt > 0L) r.snoozeAt else r.at
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, r.id, r.title)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
        try {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun cancel(context: Context, id: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, id, "")
        am.cancel(pi)
        pi.cancel()
    }

    private fun pendingIntent(context: Context, id: Long, title: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.avatar1dev.remember.ALARM"
            putExtra(CallActivity.EXTRA_ID, id)
            putExtra(CallActivity.EXTRA_TITLE, title)
        }
        return PendingIntent.getBroadcast(
            context,
            CallActivity.notifyId(id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
