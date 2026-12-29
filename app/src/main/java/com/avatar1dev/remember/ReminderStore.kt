package com.avatar1dev.remember

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object ReminderStore {
    private const val PREFS = "remember_prefs"
    private const val KEY = "reminders"
    private const val KEY_SEEDED = "seeded_defaults"
    private const val KEY_LAST_ID = "last_id"

    fun load(context: Context): MutableList<Reminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")
        val list = mutableListOf<Reminder>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Reminder(
                        o.getLong("id"),
                        o.getString("title"),
                        o.getLong("at"),
                        o.optInt("repeat", Reminder.REPEAT_NONE),
                        o.optBoolean("enabled", true),
                        o.optBoolean("starred", false),
                        o.optString("category", "General").ifEmpty { "General" },
                        o.optString("alertType", Reminder.ALERT_CALL).ifEmpty { Reminder.ALERT_CALL }
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun save(context: Context, list: List<Reminder>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("title", r.title)
                    .put("at", r.at)
                    .put("repeat", r.repeat)
                    .put("enabled", r.enabled)
                    .put("starred", r.starred)
                    .put("category", r.category)
                    .put("alertType", r.alertType)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, arr.toString()).apply()
    }

    private fun newId(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_ID, 0L)
        val id = maxOf(System.currentTimeMillis(), last + 1)
        prefs.edit().putLong(KEY_LAST_ID, id).apply()
        return id
    }

    fun find(context: Context, id: Long): Reminder? = load(context).firstOrNull { it.id == id }

    fun add(context: Context, title: String, at: Long, repeat: Int = Reminder.REPEAT_NONE): Reminder {
        val list = load(context)
        val r = Reminder(newId(context), title, at, repeat)
        list.add(r)
        save(context, list)
        return r
    }

    fun update(context: Context, r: Reminder) {
        val list = load(context)
        val i = list.indexOfFirst { it.id == r.id }
        if (i >= 0) {
            list[i] = r
            save(context, list)
        }
    }

    fun remove(context: Context, id: Long) {
        val list = load(context).filter { it.id != id }.toMutableList()
        save(context, list)
    }

    // Add 10 example reminders one time. Return the new reminders so the caller can schedule them.
    fun seedDefaults(context: Context): List<Reminder> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SEEDED, false)) return emptyList()
        val now = System.currentTimeMillis()
        val list = load(context)
        val added = mutableListOf<Reminder>()
        examples.forEach { e ->
            val base = todayAt(e.hour, e.minute)
            val at = Repeats.nextAt(base, e.repeat, now)
            val r = Reminder(newId(context), e.title, at, e.repeat)
            added.add(r)
            list.add(r)
        }
        save(context, list)
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        return added
    }

    private fun todayAt(hour: Int, minute: Int): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, hour)
        c.set(Calendar.MINUTE, minute)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private data class Example(val title: String, val hour: Int, val minute: Int, val repeat: Int)

    private val examples = listOf(
        Example("Drink a glass of water", 9, 0, Reminder.REPEAT_DAILY),
        Example("Take your vitamins", 8, 30, Reminder.REPEAT_DAILY),
        Example("Stand up and stretch", 11, 0, Reminder.REPEAT_WEEKDAYS),
        Example("Pack your bag for tomorrow", 18, 0, Reminder.REPEAT_WEEKDAYS),
        Example("Call your parents", 19, 0, Reminder.REPEAT_WEEKLY),
        Example("Water the plants", 9, 30, Reminder.REPEAT_WEEKLY),
        Example("Take out the trash", 18, 30, Reminder.REPEAT_WEEKLY),
        Example("Read for 20 minutes", 21, 0, Reminder.REPEAT_DAILY),
        Example("Plan tomorrow", 20, 30, Reminder.REPEAT_WEEKDAYS),
        Example("Go to bed on time", 22, 30, Reminder.REPEAT_DAILY)
    )
}
