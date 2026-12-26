package com.avatar1dev.remember

import android.content.Context

object AppPrefs {
    private const val PREFS = "remember_prefs"
    private const val KEY_DYNAMIC = "dynamic_color"
    private const val KEY_VOICE = "voice_id"

    fun dynamicColor(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DYNAMIC, true)

    fun setDynamicColor(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DYNAMIC, on).apply()
    }

    fun voiceId(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_VOICE, Voices.default.id)

    fun setVoiceId(context: Context, id: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_VOICE, id).apply()
    }
}
