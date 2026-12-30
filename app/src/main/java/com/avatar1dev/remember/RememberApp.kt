package com.avatar1dev.remember

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

class RememberApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyTheme(this)
    }

    companion object {
        // Follow the saved Theme setting: Auto (system), Light or Dark.
        fun applyTheme(context: Context) {
            AppCompatDelegate.setDefaultNightMode(
                when (AppPrefs.themeMode(context)) {
                    AppPrefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                    AppPrefs.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
            )
        }
    }
}
