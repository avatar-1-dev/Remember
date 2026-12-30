package com.avatar1dev.remember

import android.content.Context

// Called when a reminder fires. Returns false when the reminder was already handled.
object ReminderFire {
    fun consume(context: Context, id: Long): Boolean {
        val found = ReminderStore.find(context, id) ?: return false
        val now = System.currentTimeMillis()

        // Snooze wake-up: the reminder rings again 10 minutes later,
        // then goes back to its normal schedule.
        if (found.snoozeAt > 0L) {
            val cleared = found.copy(snoozeAt = 0L)
            if (cleared.repeat != Reminder.REPEAT_NONE) {
                ReminderStore.update(context, cleared)
                if (cleared.at > now) AlarmScheduler.schedule(context, cleared)
            } else {
                ReminderStore.remove(context, cleared.id)
            }
            return true
        }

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
