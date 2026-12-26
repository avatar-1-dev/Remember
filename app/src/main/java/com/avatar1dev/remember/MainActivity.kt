package com.avatar1dev.remember

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var adapter: ReminderAdapter
    private lateinit var emptyState: View
    private lateinit var countLabel: TextView
    private var chosenAt: Long = 0L
    private val fmt = SimpleDateFormat("EEE, dd MMM, h:mm a", Locale.getDefault())

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val titleInput = findViewById<EditText>(R.id.titleInput)
        val timeLabel = findViewById<TextView>(R.id.timeLabel)
        val timeRow = findViewById<View>(R.id.timeRow)
        val recycler = findViewById<RecyclerView>(R.id.listView)
        emptyState = findViewById(R.id.emptyState)
        countLabel = findViewById(R.id.countLabel)

        adapter = ReminderAdapter { item -> confirmDelete(item) }
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        chosenAt = nextMinute()
        timeLabel.text = fmt.format(Date(chosenAt))

        timeRow.setOnClickListener {
            val cal = Calendar.getInstance().apply { timeInMillis = chosenAt }
            TimePickerDialog(this, { _, h, m ->
                val c = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, m)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (c.timeInMillis <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1)
                chosenAt = c.timeInMillis
                timeLabel.text = fmt.format(Date(chosenAt))
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }

        findViewById<View>(R.id.addButton).setOnClickListener {
            val title = titleInput.text.toString().trim()
            if (title.isEmpty()) {
                Toast.makeText(this, "Type a reminder first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (chosenAt <= System.currentTimeMillis()) {
                chosenAt = nextMinute()
                timeLabel.text = fmt.format(Date(chosenAt))
            }
            val r = ReminderStore.add(this, title, chosenAt)
            AlarmScheduler.schedule(this, r)
            titleInput.setText("")
            chosenAt = nextMinute()
            timeLabel.text = fmt.format(Date(chosenAt))
            refresh()
            Toast.makeText(this, "Reminder set", Toast.LENGTH_SHORT).show()
            askPermissions()
        }

        askPermissions()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun confirmDelete(item: Reminder) {
        AlertDialog.Builder(this)
            .setTitle("Delete reminder?")
            .setMessage(item.title)
            .setPositiveButton("Delete") { _, _ ->
                AlarmScheduler.cancel(this, item.id)
                ReminderStore.remove(this, item.id)
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun refresh() {
        val list = ReminderStore.load(this).sortedBy { it.at }
        adapter.submit(list)
        emptyState.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        countLabel.text = if (list.isEmpty()) "" else list.size.toString() + " set"
    }

    private fun nextMinute(): Long {
        val c = Calendar.getInstance()
        c.add(Calendar.MINUTE, 1)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun askPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                val prefs = getSharedPreferences("remember_prefs", Context.MODE_PRIVATE)
                if (!prefs.getBoolean("asked_exact", false)) {
                    prefs.edit().putBoolean("asked_exact", true).apply()
                    AlertDialog.Builder(this)
                        .setTitle("Allow exact alarms")
                        .setMessage("Remember needs the alarm permission to call you on time. Allow it in settings.")
                        .setPositiveButton("Open settings") { _, _ ->
                            startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                            )
                        }
                        .setNegativeButton("Later", null)
                        .show()
                }
            }
        }
    }
}
