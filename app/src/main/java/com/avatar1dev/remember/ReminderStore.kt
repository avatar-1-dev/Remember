package com.avatar1dev.remember

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ReminderStore {
    private const val PREFS = "remember_prefs"
    private const val KEY = "reminders"

    fun load(context: Context): MutableList<Reminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")
        val list = mutableListOf<Reminder>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Reminder(o.getLong("id"), o.getString("title"), o.getLong("at")))
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun save(context: Context, list: List<Reminder>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().put("id", r.id).put("title", r.title).put("at", r.at))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, arr.toString()).apply()
    }

    fun add(context: Context, title: String, at: Long): Reminder {
        val list = load(context)
        val r = Reminder(System.currentTimeMillis(), title, at)
        list.add(r)
        save(context, list)
        return r
    }

    fun remove(context: Context, id: Long) {
        val list = load(context).filter { it.id != id }.toMutableList()
        save(context, list)
    }
}
