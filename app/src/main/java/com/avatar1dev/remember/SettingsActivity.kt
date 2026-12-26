package com.avatar1dev.remember

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.radiobutton.MaterialRadioButton

class SettingsActivity : AppCompatActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSample: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        if (AppPrefs.dynamicColor(this)) DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        applySystemBars()

        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }

        val dynamicSwitch = findViewById<MaterialSwitch>(R.id.dynamicColorSwitch)
        val dynamicSummary = findViewById<TextView>(R.id.dynamicColorSummary)
        val canDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        dynamicSwitch.isEnabled = canDynamic
        dynamicSwitch.isChecked = canDynamic && AppPrefs.dynamicColor(this)
        if (!canDynamic) {
            dynamicSummary.text = "Needs Android 12 or newer. Shows the violet theme."
        }
        dynamicSwitch.setOnCheckedChangeListener { _, on ->
            AppPrefs.setDynamicColor(this, on)
            recreate()
        }

        // Caller voice list: 5 male and 5 female voices.
        val group = findViewById<RadioGroup>(R.id.voiceGroup)
        val selected = AppPrefs.voiceId(this)
        Voices.all.forEach { v ->
            val rb = MaterialRadioButton(this)
            rb.id = View.generateViewId()
            rb.text = v.label
            rb.textSize = 15f
            rb.tag = v.id
            rb.isChecked = v.id == selected
            val lp = RadioGroup.LayoutParams(
                RadioGroup.LayoutParams.MATCH_PARENT,
                RadioGroup.LayoutParams.WRAP_CONTENT
            )
            group.addView(rb, lp)
        }
        group.setOnCheckedChangeListener { g, checkedId ->
            val checked = g.findViewById<MaterialRadioButton>(checkedId)
            val id = checked?.tag as? Int ?: return@setOnCheckedChangeListener
            AppPrefs.setVoiceId(this, id)
        }
        findViewById<MaterialButton>(R.id.testVoiceButton).setOnClickListener { testVoice() }

        findViewById<MaterialButton>(R.id.popupSettingsButton).setOnClickListener { openPopupSettings() }
        findViewById<MaterialButton>(R.id.notifSettingsButton).setOnClickListener {
            try {
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                )
            } catch (_: Exception) {
            }
        }

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: Exception) {
            ""
        }
        findViewById<TextView>(R.id.versionLabel).text = "Remember $version"
    }

    override fun onResume() {
        super.onResume()
        refreshCallStatus()
    }

    private fun refreshCallStatus() {
        val popupStatus = findViewById<TextView>(R.id.popupStatus)
        val popupButton = findViewById<MaterialButton>(R.id.popupSettingsButton)
        val popupNote = findViewById<TextView>(R.id.popupNote)
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(NotificationManager::class.java)
            val ok = nm?.canUseFullScreenIntent() == true
            popupStatus.text = if (ok) "On" else "Off"
            popupButton.visibility = if (ok) View.GONE else View.VISIBLE
            popupNote.text = if (ok) {
                "Calls can pop up over other apps and the lock screen."
            } else {
                "Without this, a call shows only as a banner at the top."
            }
        } else {
            popupStatus.text = "On"
            popupButton.visibility = View.GONE
            popupNote.text = "Calls can pop up over other apps and the lock screen."
        }

        val notifStatus = findViewById<TextView>(R.id.notifStatus)
        val notifButton = findViewById<MaterialButton>(R.id.notifSettingsButton)
        val granted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        notifStatus.text = if (granted) "On" else "Off"
        notifButton.visibility = if (granted) View.GONE else View.VISIBLE
    }

    private fun openPopupSettings() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun testVoice() {
        if (tts == null) {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    pendingSample?.let {
                        runTestVoice(it)
                        pendingSample = null
                    }
                }
            }
        }
        if (ttsReady) runTestVoice(SAMPLE) else pendingSample = SAMPLE
    }

    private fun runTestVoice(text: String) {
        val engine = tts ?: return
        Voices.apply(engine, Voices.get(AppPrefs.voiceId(this)))
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice_test_" + System.currentTimeMillis())
    }

    private fun applySystemBars() {
        val bg = MaterialColors.getColor(window.decorView, android.R.attr.colorBackground, Color.TRANSPARENT)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    companion object {
        private const val SAMPLE = "Hi. This is your reminder."
    }
}
