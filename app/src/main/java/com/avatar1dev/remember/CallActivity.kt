package com.avatar1dev.remember

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale

class CallActivity : AppCompatActivity() {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var glowAnim: ObjectAnimator? = null
    private var outerGlowAnim: ObjectAnimator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeak: String? = null
    private var reminderId: Long = 0L
    private var title: String = ""
    private var voiceName: String = ""
    private var voiceFemale: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyEdgeToEdgeFullscreen()
        setContentView(R.layout.activity_call)
        applyContentInsets()

        // The reminder has fired. Move a repeating reminder to its next time,
        // or remove a one-time reminder. If it was already handled, close.
        if (!bindIntent(intent)) {
            cancelNotificationById(intent.getLongExtra(EXTRA_ID, 0L))
            finish()
            return
        }
        updateCallUi()

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                runOnUiThread {
                    // First call and no voice picked yet: use the first real voice on the phone.
                    if (voiceName.isEmpty()) {
                        val first = Voices.available(tts!!, Locale.getDefault()).firstOrNull()
                        if (first != null) {
                            voiceName = first.name
                            voiceFemale = first.isFemale
                            AppPrefs.setVoice(this, voiceName, voiceFemale)
                            updateCallUi()
                        }
                    }
                    pendingSpeak?.let {
                        speakNow(it)
                        pendingSpeak = null
                    }
                }
            }
        }

        findViewById<View>(R.id.answerButton).setOnClickListener { answer() }
        findViewById<View>(R.id.declineButton).setOnClickListener {
            cancelNotification()
            stopRinging()
            finish()
        }
        findViewById<View>(R.id.doneButton).setOnClickListener {
            cancelNotification()
            stopRinging()
            finish()
        }
        findViewById<View>(R.id.snoozeButton).setOnClickListener {
            cancelNotification()
            stopRinging()
            val next = System.currentTimeMillis() + 10 * 60 * 1000L
            val r = ReminderStore.add(this, title, next)
            AlarmScheduler.schedule(this, r)
            finish()
        }

        if (intent.getBooleanExtra(EXTRA_ANSWER, false)) answer(animate = false) else startRinging()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newId = intent.getLongExtra(EXTRA_ID, 0L)
        if (!ReminderFire.consume(this, newId)) return
        stopRinging()
        tts?.stop()
        reminderId = newId
        title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.default_reminder_title)
        resetToIncoming()
        updateCallUi()
        if (intent.getBooleanExtra(EXTRA_ANSWER, false)) answer(animate = false) else startRinging()
    }

    private fun applyEdgeToEdgeFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    private fun applyContentInsets() {
        val content = findViewById<View>(R.id.callContent)
        val baseStart = content.paddingStart
        val baseTop = content.paddingTop
        val baseEnd = content.paddingEnd
        val baseBottom = content.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(content) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            content.setPaddingRelative(
                baseStart + bars.left,
                baseTop + bars.top,
                baseEnd + bars.right,
                baseBottom + bars.bottom
            )
            insets
        }
    }

    private fun bindIntent(intent: Intent): Boolean {
        reminderId = intent.getLongExtra(EXTRA_ID, 0L)
        title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.default_reminder_title)
        return ReminderFire.consume(this, reminderId)
    }

    private fun updateCallUi() {
        voiceName = AppPrefs.voiceName(this)
        voiceFemale = AppPrefs.voiceFemale(this)
        val avatar = findViewById<ImageView>(R.id.callerAvatar)
        avatar.setImageResource(Avatars.iconFor(voiceFemale))
        avatar.backgroundTintList = ColorStateList.valueOf(
            Avatars.colorFor(voiceFemale, Avatars.seedFor(title, reminderId))
        )
        findViewById<TextView>(R.id.callerName).setText(R.string.app_name)
        findViewById<TextView>(R.id.reminderText).text = title
    }

    private fun resetToIncoming() {
        val incoming = findViewById<View>(R.id.incomingButtons)
        val after = findViewById<View>(R.id.afterAnswerButtons)
        incoming.animate().cancel()
        after.animate().cancel()
        incoming.alpha = 1f
        incoming.translationY = 0f
        incoming.visibility = View.VISIBLE
        after.visibility = View.GONE
        findViewById<TextView>(R.id.statusText).text = ""
    }

    private fun answer(animate: Boolean = true) {
        cancelNotification()
        stopRinging()
        val incoming = findViewById<View>(R.id.incomingButtons)
        val after = findViewById<View>(R.id.afterAnswerButtons)
        val statusText = findViewById<TextView>(R.id.statusText)
        statusText.setText(R.string.call_status_speaking)

        if (animate && ValueAnimator.areAnimatorsEnabled() && incoming.visibility == View.VISIBLE) {
            incoming.animate()
                .alpha(0f)
                .translationY(12f)
                .setDuration(160L)
                .withEndAction {
                    incoming.visibility = View.GONE
                    incoming.alpha = 1f
                    incoming.translationY = 0f
                    after.alpha = 0f
                    after.translationY = 14f
                    after.visibility = View.VISIBLE
                    after.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(220L)
                        .start()
                }
                .start()
        } else {
            incoming.visibility = View.GONE
            after.alpha = 1f
            after.translationY = 0f
            after.visibility = View.VISIBLE
        }
        speak(title)
    }

    private fun speak(text: String) {
        if (ttsReady) speakNow(text) else pendingSpeak = text
    }

    private fun speakNow(text: String) {
        val engine = tts ?: return
        Voices.apply(engine, voiceName, voiceFemale)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "remember_tts_" + System.currentTimeMillis())
    }

    private fun startRinging() {
        startPulse()
        try {
            ringtone = RingtoneManager.getRingtone(
                applicationContext,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            )
            ringtone?.play()
        } catch (_: Exception) {
        }
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            }
            val pattern = longArrayOf(0, 1000, 1000)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun startPulse() {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val glow = findViewById<View>(R.id.callerGlow) ?: return
        val outer = findViewById<View>(R.id.callerGlowOuter)
        glowAnim?.cancel()
        outerGlowAnim?.cancel()

        glow.scaleX = 0.94f
        glow.scaleY = 0.94f
        glow.alpha = 0.95f
        glowAnim = ObjectAnimator.ofPropertyValuesHolder(
            glow,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.94f, 1.16f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.94f, 1.16f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.95f, 0.3f)
        ).apply {
            duration = 1150L
            interpolator = AccelerateDecelerateInterpolator()
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }

        if (outer != null) {
            outer.scaleX = 0.9f
            outer.scaleY = 0.9f
            outer.alpha = 0.65f
            outerGlowAnim = ObjectAnimator.ofPropertyValuesHolder(
                outer,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.9f, 1.32f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.9f, 1.32f),
                PropertyValuesHolder.ofFloat(View.ALPHA, 0.65f, 0f)
            ).apply {
                duration = 1600L
                startDelay = 250L
                interpolator = AccelerateDecelerateInterpolator()
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                start()
            }
        }
    }

    private fun stopPulse() {
        glowAnim?.cancel()
        glowAnim = null
        outerGlowAnim?.cancel()
        outerGlowAnim = null
        findViewById<View>(R.id.callerGlow)?.apply {
            scaleX = 1f
            scaleY = 1f
            alpha = 0.8f
        }
        findViewById<View>(R.id.callerGlowOuter)?.apply {
            scaleX = 1f
            scaleY = 1f
            alpha = 0.45f
        }
    }

    private fun stopRinging() {
        stopPulse()
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun cancelNotification() {
        cancelNotificationById(reminderId)
    }

    private fun cancelNotificationById(id: Long) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(notifyId(id))
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        stopRinging()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_ANSWER = "answer"
        private const val CHANNEL_ID = "reminder_calls_v2"

        fun notifyId(id: Long): Int = (id % Int.MAX_VALUE).toInt()

        private fun actionCode(id: Long, slot: Int): Int = (notifyId(id) % 100_000_000) * 10 + slot

        fun start(context: Context, id: Long, title: String) {
            val female = AppPrefs.voiceFemale(context)
            val seed = Avatars.seedFor(title, id)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val intent = Intent(context, CallActivity::class.java).apply {
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_TITLE, title)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            val pi = PendingIntent.getActivity(context, notifyId(id), intent, flags)

            val answerIntent = Intent(context, CallActivity::class.java).apply {
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ANSWER, true)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            val answerPi = PendingIntent.getActivity(context, actionCode(id, 1), answerIntent, flags)

            val declineIntent = Intent(context, CallActionReceiver::class.java).apply {
                action = CallActionReceiver.ACTION_DECLINE
                putExtra(EXTRA_ID, id)
            }
            val declinePi = PendingIntent.getBroadcast(context, actionCode(id, 2), declineIntent, flags)

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.channel_calls_name),
                    NotificationManager.IMPORTANCE_HIGH
                )
                ch.description = context.getString(R.string.channel_calls_description)
                ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                // The call screen plays the ringtone and the vibration.
                ch.setSound(null, null)
                ch.enableVibration(false)
                nm.createNotificationChannel(ch)
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_reminder_call)
                .setLargeIcon(Avatars.bitmap(context, female, seed))
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(title)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(pi)
                .addAction(0, context.getString(R.string.action_decline), declinePi)
                .addAction(0, context.getString(R.string.action_answer), answerPi)

            // Guard full-screen intent on Android 14+ when user has not granted it.
            val canFullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                nm.canUseFullScreenIntent()
            if (canFullScreen) {
                builder.setFullScreenIntent(pi, true)
            }

            val notif = builder.build()

            try {
                nm.notify(notifyId(id), notif)
            } catch (_: SecurityException) {
            }

            // Also try to open the call screen directly when the app is in use.
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }
}
