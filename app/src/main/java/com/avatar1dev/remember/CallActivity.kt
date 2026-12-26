package com.avatar1dev.remember

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import java.util.Locale

class CallActivity : AppCompatActivity() {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeak: String? = null
    private var reminderId: Long = 0L
    private var title: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call)

        reminderId = intent.getLongExtra(EXTRA_ID, 0L)
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Reminder"

        // The reminder has fired. Move a repeating reminder to its next time.
        // Remove a one-time reminder from the pending list.
        val found = ReminderStore.find(this, reminderId)
        if (found != null && found.repeat != Reminder.REPEAT_NONE) {
            val updated = found.copy(at = Repeats.nextAt(found.at, found.repeat))
            ReminderStore.update(this, updated)
            AlarmScheduler.schedule(this, updated)
        } else {
            ReminderStore.remove(this, reminderId)
        }

        findViewById<TextView>(R.id.callerName).text = "Remember"
        findViewById<TextView>(R.id.reminderText).text = title

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                ttsReady = true
                pendingSpeak?.let {
                    speakNow(it)
                    pendingSpeak = null
                }
            }
        }

        findViewById<Button>(R.id.answerButton).setOnClickListener { answer() }
        findViewById<Button>(R.id.declineButton).setOnClickListener {
            cancelNotification()
            stopRinging()
            finish()
        }
        findViewById<Button>(R.id.doneButton).setOnClickListener {
            cancelNotification()
            stopRinging()
            finish()
        }
        findViewById<Button>(R.id.snoozeButton).setOnClickListener {
            cancelNotification()
            stopRinging()
            val next = System.currentTimeMillis() + 10 * 60 * 1000L
            val r = ReminderStore.add(this, title, next)
            AlarmScheduler.schedule(this, r)
            finish()
        }

        startRinging()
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
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "remember_tts")
    }

    private fun startRinging() {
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

    private fun stopRinging() {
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
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(notifyId(reminderId))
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
        private const val CHANNEL_ID = "reminder_calls"

        fun notifyId(id: Long): Int = (id % Int.MAX_VALUE).toInt()

        fun start(context: Context, id: Long, title: String) {
            val intent = Intent(context, CallActivity::class.java).apply {
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_TITLE, title)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            val pi = PendingIntent.getActivity(
                context,
                notifyId(id),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Reminder calls",
                    NotificationManager.IMPORTANCE_HIGH
                )
                ch.description = "Incoming reminder calls"
                nm.createNotificationChannel(ch)
            }

            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle("Remember")
                .setContentText(title)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setAutoCancel(true)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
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
