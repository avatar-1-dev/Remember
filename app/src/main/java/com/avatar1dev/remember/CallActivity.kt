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
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import java.util.Locale

class CallActivity : AppCompatActivity() {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var glowAnim: ObjectAnimator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeak: String? = null
    private var reminderId: Long = 0L
    private var title: String = ""
    private var voiceName: String = ""
    private var voiceFemale: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call)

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

        if (intent.getBooleanExtra(EXTRA_ANSWER, false)) answer() else startRinging()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newId = intent.getLongExtra(EXTRA_ID, 0L)
        if (!ReminderFire.consume(this, newId)) return
        stopRinging()
        tts?.stop()
        reminderId = newId
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Reminder"
        resetToIncoming()
        updateCallUi()
        if (intent.getBooleanExtra(EXTRA_ANSWER, false)) answer() else startRinging()
    }

    private fun bindIntent(intent: Intent): Boolean {
        reminderId = intent.getLongExtra(EXTRA_ID, 0L)
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Reminder"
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
        findViewById<TextView>(R.id.callerName).text = "Remember"
        findViewById<TextView>(R.id.reminderText).text = title
    }

    private fun resetToIncoming() {
        findViewById<View>(R.id.incomingButtons).visibility = View.VISIBLE
        findViewById<View>(R.id.afterAnswerButtons).visibility = View.GONE
        findViewById<TextView>(R.id.statusText).text = ""
    }

    private fun answer() {
        cancelNotification()
        stopRinging()
        findViewById<View>(R.id.incomingButtons).visibility = View.GONE
        findViewById<View>(R.id.afterAnswerButtons).visibility = View.VISIBLE
        findViewById<TextView>(R.id.statusText).text = "Speaking your reminder..."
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
        val glow = findViewById<View>(R.id.callerGlow) ?: return
        glowAnim?.cancel()
        glow.scaleX = 1f
        glow.scaleY = 1f
        glow.alpha = 1f
        glowAnim = ObjectAnimator.ofPropertyValuesHolder(
            glow,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.16f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.16f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.35f)
        ).apply {
            duration = 1100
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    private fun stopPulse() {
        glowAnim?.cancel()
        glowAnim = null
        val glow = findViewById<View>(R.id.callerGlow) ?: return
        glow.scaleX = 1f
        glow.scaleY = 1f
        glow.alpha = 1f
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
                    "Reminder calls",
                    NotificationManager.IMPORTANCE_HIGH
                )
                ch.description = "Incoming reminder calls"
                ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                // The call screen plays the ringtone and the vibration.
                ch.setSound(null, null)
                ch.enableVibration(false)
                nm.createNotificationChannel(ch)
            }

            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_call)
                .setLargeIcon(Avatars.bitmap(context, female, seed))
                .setContentTitle("Remember")
                .setContentText(title)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .addAction(0, "Decline", declinePi)
                .addAction(0, "Answer", answerPi)
                .build()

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
