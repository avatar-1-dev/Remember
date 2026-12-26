package com.avatar1dev.remember

import android.content.Context

// Called when a reminder fires. Returns false when the reminder was already handled.
object ReminderFire {
    fun consume(context: Context, id: Long): Boolean {
        val found = ReminderStore.find(context, id) ?: return false
        val now = System.currentTimeMillis()
        if (found.at > now + 60_000L) return false
        if (found.repeat != Reminder.REPEAT_NONE) {
            // Move a repeating reminder to its next time.
            val updated = found.copy(at = Repeats.nextAt(found.at, found.repeat, now))
            ReminderStore.update(context, updated)
            AlarmScheduler.schedule(context, updated)
        } else {
            ReminderStore.remove(context, id)
        }
        return true
    }
}
