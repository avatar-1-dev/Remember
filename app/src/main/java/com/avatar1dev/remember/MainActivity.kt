package com.avatar1dev.remember

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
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
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var adapter: ReminderAdapter
    private lateinit var emptyState: View
    private lateinit var countLabel: TextView
    private lateinit var titleInput: EditText
    private lateinit var timeLabel: TextView
    private lateinit var repeatLabel: TextView
    private lateinit var formLabel: TextView
    private lateinit var cancelEdit: TextView
    private lateinit var addButton: TextView
    private var chosenAt: Long = 0L
    private var chosenRepeat: Int = Reminder.REPEAT_NONE
    private var editingId: Long? = null
    private val fmt = SimpleDateFormat("EEE, dd MMM, h:mm a", Locale.getDefault())

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        // Material You colors from the wallpaper on Android 12 and newer.
        if (AppPrefs.dynamicColor(this)) DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applySystemBars()

        findViewById<View>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        titleInput = findViewById(R.id.titleInput)
        timeLabel = findViewById(R.id.timeLabel)
        repeatLabel = findViewById(R.id.repeatLabel)
        formLabel = findViewById(R.id.formLabel)
        cancelEdit = findViewById(R.id.cancelEdit)
        addButton = findViewById(R.id.addButton)
        val timeRow = findViewById<View>(R.id.timeRow)
        val repeatRow = findViewById<View>(R.id.repeatRow)
        val recycler = findViewById<RecyclerView>(R.id.listView)
        emptyState = findViewById(R.id.emptyState)
        countLabel = findViewById(R.id.countLabel)

        adapter = ReminderAdapter(
            onEdit = { item -> startEdit(item) },
            onDelete = { item -> confirmDelete(item) }
        )
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        // Add the example reminders once on first launch.
        ReminderStore.seedDefaults(this).forEach { AlarmScheduler.schedule(this, it) }

        resetForm()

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
                updateTimeLabel()
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }

        repeatRow.setOnClickListener {
            val labels = Repeats.all.map { Repeats.label(it) }.toTypedArray()
            val checked = Repeats.all.indexOf(chosenRepeat).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("Repeat")
                .setSingleChoiceItems(labels, checked) { dialog, which ->
                    chosenRepeat = Repeats.all[which]
                    repeatLabel.text = Repeats.label(chosenRepeat)
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        addButton.setOnClickListener { saveFromForm() }
        cancelEdit.setOnClickListener { resetForm() }

        askPermissions()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun saveFromForm() {
        val title = titleInput.text.toString().trim()
        if (title.isEmpty()) {
            Toast.makeText(this, "Type a reminder first", Toast.LENGTH_SHORT).show()
            return
        }
        if (chosenAt <= System.currentTimeMillis()) {
            chosenAt = nextMinute()
        }
        val id = editingId
        if (id != null) {
            val old = ReminderStore.find(this, id)
            if (old != null) {
                AlarmScheduler.cancel(this, id)
                val updated = old.copy(title = title, at = chosenAt, repeat = chosenRepeat)
                ReminderStore.update(this, updated)
                AlarmScheduler.schedule(this, updated)
                Toast.makeText(this, "Reminder saved", Toast.LENGTH_SHORT).show()
            }
        } else {
            val r = ReminderStore.add(this, title, chosenAt, chosenRepeat)
            AlarmScheduler.schedule(this, r)
            Toast.makeText(this, "Reminder set", Toast.LENGTH_SHORT).show()
        }
        resetForm()
        refresh()
        askPermissions()
    }

    private fun startEdit(item: Reminder) {
        editingId = item.id
        titleInput.setText(item.title)
        titleInput.setSelection(titleInput.text.length)
        chosenAt = item.at
        chosenRepeat = item.repeat
        updateTimeLabel()
        repeatLabel.text = Repeats.label(chosenRepeat)
        formLabel.text = "Edit reminder"
        cancelEdit.visibility = View.VISIBLE
        addButton.text = "Save changes"
    }

    private fun resetForm() {
        editingId = null
        titleInput.setText("")
        chosenAt = nextMinute()
        chosenRepeat = Reminder.REPEAT_NONE
        updateTimeLabel()
        repeatLabel.text = Repeats.label(chosenRepeat)
        formLabel.text = "New reminder"
        cancelEdit.visibility = View.GONE
        addButton.text = "Add reminder"
    }

    private fun updateTimeLabel() {
        timeLabel.text = fmt.format(Date(chosenAt))
    }

    private fun confirmDelete(item: Reminder) {
        AlertDialog.Builder(this)
            .setTitle("Delete reminder?")
            .setMessage(item.title)
            .setPositiveButton("Delete") { _, _ ->
                AlarmScheduler.cancel(this, item.id)
                ReminderStore.remove(this, item.id)
                if (editingId == item.id) resetForm()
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

    private fun applySystemBars() {
        val bg = MaterialColors.getColor(window.decorView, android.R.attr.colorBackground, Color.TRANSPARENT)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night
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
