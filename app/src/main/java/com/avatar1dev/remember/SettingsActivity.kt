package com.avatar1dev.remember

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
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
import java.util.Locale

class SettingsActivity : AppCompatActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSample: String? = null
    private var realVoices: List<RealVoice> = emptyList()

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

        // Real caller voices: ask the phone's text-to-speech engine for its voices.
        findViewById<TextView>(R.id.voiceStatus).text = "Looking for voices on this phone..."
        findViewById<RadioGroup>(R.id.voiceGroup).setOnCheckedChangeListener { g, checkedId ->
            val checked = g.findViewById<MaterialRadioButton>(checkedId)
            val name = checked?.tag as? String ?: return@setOnCheckedChangeListener
            val voice = realVoices.firstOrNull { it.name == name } ?: return@setOnCheckedChangeListener
            AppPrefs.setVoice(this, voice.name, voice.isFemale)
        }
        findViewById<MaterialButton>(R.id.testVoiceButton).setOnClickListener { testVoice() }
        findViewById<MaterialButton>(R.id.ttsSettingsButton).setOnClickListener { openPhoneVoiceSettings() }

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                runOnUiThread {
                    populateVoices()
                    pendingSample?.let {
                        runTestVoice(it)
                        pendingSample = null
                    }
                }
            } else {
                runOnUiThread {
                    findViewById<TextView>(R.id.voiceStatus).text =
                        "The text-to-speech engine did not start. Open phone voice settings to install one."
                }
            }
        }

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

    private fun populateVoices() {
        val engine = tts ?: return
        realVoices = Voices.available(engine, Locale.getDefault())
        val group = findViewById<RadioGroup>(R.id.voiceGroup)
        val status = findViewById<TextView>(R.id.voiceStatus)
        group.removeAllViews()

        if (realVoices.isEmpty()) {
            status.text =
                "No real voices found for this language. Open phone voice settings and install a text-to-speech engine or voice data."
            return
        }

        val males = realVoices.count { it.gender == "Male" }
        val females = realVoices.count { it.gender == "Female" }
        status.text = if (males + females > 0) {
            "Found " + realVoices.size + " real voices on this phone: " +
                males + " male, " + females + " female. They come from the phone's text-to-speech engine."
        } else {
            "Found " + realVoices.size + " real voices on this phone."
        }

        var selected = AppPrefs.voiceName(this)
        if (realVoices.none { it.name == selected }) {
            val first = realVoices.first()
            selected = first.name
            AppPrefs.setVoice(this, first.name, first.isFemale)
        }

        realVoices.forEach { v ->
            val rb = MaterialRadioButton(this)
            rb.id = View.generateViewId()
            rb.text = v.label
            rb.textSize = 15f
            rb.tag = v.name
            rb.isChecked = v.name == selected
            val lp = RadioGroup.LayoutParams(
                RadioGroup.LayoutParams.MATCH_PARENT,
                RadioGroup.LayoutParams.WRAP_CONTENT
            )
            group.addView(rb, lp)
        }
    }

    private fun openPhoneVoiceSettings() {
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
            }
        }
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
            popupNote.text = "Calls can pop over other apps and the lock screen."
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
                    runOnUiThread {
                        populateVoices()
                        runTestVoice(SAMPLE)
                    }
                }
            }
        }
        if (ttsReady && realVoices.isNotEmpty()) runTestVoice(SAMPLE) else pendingSample = SAMPLE
    }

    private fun runTestVoice(text: String) {
        val engine = tts ?: return
        val name = AppPrefs.voiceName(this).ifEmpty { realVoices.firstOrNull()?.name ?: "" }
        val female = realVoices.firstOrNull { it.name == name }?.isFemale ?: AppPrefs.voiceFemale(this)
        Voices.apply(engine, name, female)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice_test_" + System.currentTimeMillis())
    }

    private fun applySystemBars() {
        val bg = MaterialColors.getColor(window.decorView, android.R.attr.colorBackground, Color.TRANSPARENT)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night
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
