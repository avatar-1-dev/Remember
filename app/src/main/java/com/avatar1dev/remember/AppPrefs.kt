package com.avatar1dev.remember

import android.content.Context

object AppPrefs {
    private const val PREFS = "remember_prefs"
    private const val KEY_DYNAMIC = "dynamic_color"
    private const val KEY_VOICE_NAME = "voice_name"
    private const val KEY_VOICE_FEMALE = "voice_female"

    fun dynamicColor(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DYNAMIC, true)

    fun setDynamicColor(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DYNAMIC, on).apply()
    }

    // Engine name of the chosen real voice. Empty when the user did not pick one yet.
    fun voiceName(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VOICE_NAME, "") ?: ""

    fun setVoice(context: Context, name: String, female: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_VOICE_NAME, name)
            .putBoolean(KEY_VOICE_FEMALE, female)
            .apply()
    }

    fun voiceFemale(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_VOICE_FEMALE, false)
}
