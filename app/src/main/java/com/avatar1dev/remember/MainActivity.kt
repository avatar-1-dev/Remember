package com.avatar1dev.remember

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var rootContainer: View
    private lateinit var listView: RecyclerView
    private lateinit var scheduleListView: RecyclerView
    private lateinit var adapter: ReminderAdapter
    private lateinit var scheduleAdapter: ReminderAdapter
    private lateinit var emptyState: View
    private lateinit var scheduleEmpty: View
    private lateinit var countLabel: TextView
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var fabAdd: FloatingActionButton
    private lateinit var openSettingsButton: View

    private lateinit var homeContainer: View
    private lateinit var scheduleContainer: View
    private lateinit var settingsContainer: View

    private var chosenAt: Long = 0L
    private var chosenRepeat: Int = Reminder.REPEAT_NONE
    private var editingId: Long? = null
    private var pendingSave: PendingSave? = null
    private val fmt = SimpleDateFormat("EEE, dd MMM, h:mm a", Locale.getDefault())

    private data class PendingSave(
        val title: String,
        val at: Long,
        val repeat: Int,
        val editingId: Long?
    )

    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingSave
        pendingSave = null
        if (pending != null) {
            commitSave(pending, notifyDenied = !granted)
        } else if (!granted) {
            showNotificationsOffSnackbar()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (AppPrefs.dynamicColor(this)) DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        homeContainer = findViewById(R.id.homeContainer)
        scheduleContainer = findViewById(R.id.scheduleContainer)
        settingsContainer = findViewById(R.id.settingsContainer)
        listView = findViewById(R.id.listView)
        scheduleListView = findViewById(R.id.scheduleListView)
        emptyState = findViewById(R.id.emptyState)
        scheduleEmpty = findViewById(R.id.scheduleEmpty)
        countLabel = findViewById(R.id.countLabel)
        bottomNav = findViewById(R.id.bottomNav)
        fabAdd = findViewById(R.id.fabAdd)
        openSettingsButton = findViewById(R.id.openSettingsButton)

        applySystemBars()
        applyEdgeToEdgeInsets()

        findViewById<View>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        openSettingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        adapter = ReminderAdapter(
            onEdit = { item -> showReminderSheet(item) },
            onDelete = { item -> confirmDelete(item) }
        )
        scheduleAdapter = ReminderAdapter(
            onEdit = { item -> showReminderSheet(item) },
            onDelete = { item -> confirmDelete(item) }
        )
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = adapter
        scheduleListView.layoutManager = LinearLayoutManager(this)
        scheduleListView.adapter = scheduleAdapter

        ReminderStore.seedDefaults(this).forEach { AlarmScheduler.schedule(this, it) }

        fabAdd.setOnClickListener { showReminderSheet(null) }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> showTab(0)
                R.id.nav_schedule -> showTab(1)
                R.id.nav_settings -> showTab(2)
                else -> false
            }
        }
        showTab(0)

        maybeRequestInitialNotificationPermission()
    }

    private fun showTab(index: Int): Boolean {
        homeContainer.visibility = if (index == 0) View.VISIBLE else View.GONE
        scheduleContainer.visibility = if (index == 1) View.VISIBLE else View.GONE
        settingsContainer.visibility = if (index == 2) View.VISIBLE else View.GONE
        fabAdd.visibility = if (index == 0) View.VISIBLE else View.GONE
        refresh(animate = false)
        return true
    }

    override fun onResume() {
        super.onResume()
        applySystemBars()
        refresh(animate = false)
    }

    private fun showReminderSheet(item: Reminder?) {
        editingId = item?.id
        chosenAt = item?.at ?: nextMinute()
        chosenRepeat = item?.repeat ?: Reminder.REPEAT_NONE

        val dialog = BottomSheetDialog(this)
        dialog.setContentView(R.layout.bottom_sheet_reminder)
        val titleView = dialog.findViewById<TextView>(R.id.sheetTitle)!!
        val titleInput = dialog.findViewById<EditText>(R.id.sheetTitleInput)!!
        val timeLabel = dialog.findViewById<TextView>(R.id.sheetTimeLabel)!!
        val repeatLabel = dialog.findViewById<TextView>(R.id.sheetRepeatLabel)!!
        val timeRow = dialog.findViewById<View>(R.id.sheetTimeRow)!!
        val repeatRow = dialog.findViewById<View>(R.id.sheetRepeatRow)!!
        val saveButton = dialog.findViewById<MaterialButton>(R.id.sheetSaveButton)!!
        val cancelButton = dialog.findViewById<View>(R.id.sheetCancelButton)!!

        titleView.setText(if (item == null) R.string.form_new_reminder else R.string.form_edit_reminder)
        titleInput.setText(item?.title.orEmpty())
        titleInput.setSelection(titleInput.text.length)
        timeLabel.text = fmt.format(Date(chosenAt))
        repeatLabel.text = repeatText(chosenRepeat)
        saveButton.setText(if (item == null) R.string.action_add_reminder else R.string.action_save_changes)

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

        repeatRow.setOnClickListener {
            val labels = Repeats.all.map { repeatText(it) }.toTypedArray()
            val checked = Repeats.all.indexOf(chosenRepeat).coerceAtLeast(0)
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.label_repeat)
                .setSingleChoiceItems(labels, checked) { d, which ->
                    chosenRepeat = Repeats.all[which]
                    repeatLabel.text = repeatText(chosenRepeat)
                    d.dismiss()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }

        titleInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveFromSheet(titleInput, dialog)
                true
            } else false
        }

        saveButton.setOnClickListener { saveFromSheet(titleInput, dialog) }
        cancelButton.setOnClickListener { dialog.dismiss() }

        dialog.setOnDismissListener {
            editingId = null
        }

        dialog.show()
    }

    private fun saveFromSheet(titleInput: EditText, dialog: BottomSheetDialog) {
        val title = titleInput.text.toString().trim()
        if (title.isEmpty()) {
            Toast.makeText(this, R.string.msg_type_reminder_first, Toast.LENGTH_SHORT).show()
            return
        }
        if (chosenAt <= System.currentTimeMillis()) {
            chosenAt = nextMinute()
        }
        val draft = PendingSave(title, chosenAt, chosenRepeat, editingId)

        if (needsNotificationPermission()) {
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val alreadyAsked = prefs.getBoolean(KEY_ASKED_NOTIF, false)
            if (!alreadyAsked) {
                prefs.edit().putBoolean(KEY_ASKED_NOTIF, true).apply()
                pendingSave = draft
                pendingDialog = dialog
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.notif_rationale_title)
                    .setMessage(R.string.notif_rationale_message)
                    .setPositiveButton(R.string.action_allow) { _, _ ->
                        pendingSave = draft
                        pendingDialog = dialog
                        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    .setNegativeButton(R.string.action_save_anyway) { _, _ ->
                        commitSave(draft, notifyDenied = true)
                        dialog.dismiss()
                    }
                    .show()
                return
            }
            commitSave(draft, notifyDenied = true)
            dialog.dismiss()
            return
        }

        commitSave(draft, notifyDenied = false)
        dialog.dismiss()
    }

    private var pendingDialog: BottomSheetDialog? = null

    private fun commitSave(draft: PendingSave, notifyDenied: Boolean) {
        val id = draft.editingId
        if (id != null) {
            val old = ReminderStore.find(this, id)
            if (old != null) {
                AlarmScheduler.cancel(this, id)
                val updated = old.copy(title = draft.title, at = draft.at, repeat = draft.repeat)
                ReminderStore.update(this, updated)
                AlarmScheduler.schedule(this, updated)
                if (!notifyDenied) {
                    Toast.makeText(this, R.string.msg_reminder_saved, Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            val r = ReminderStore.add(this, draft.title, draft.at, draft.repeat)
            AlarmScheduler.schedule(this, r)
            if (!notifyDenied) {
                Toast.makeText(this, R.string.msg_reminder_set, Toast.LENGTH_SHORT).show()
            }
        }
        refresh(animate = true)
        if (notifyDenied) {
            showNotificationsOffSnackbar(R.string.msg_reminder_saved_no_notif)
        }
        pendingDialog?.dismiss()
        pendingDialog = null
    }

    private fun confirmDelete(item: Reminder) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_delete_title)
            .setMessage(item.title)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                AlarmScheduler.cancel(this, item.id)
                ReminderStore.remove(this, item.id)
                refresh(animate = true)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun refresh(animate: Boolean) {
        val list = ReminderStore.load(this).sortedBy { it.at }
        adapter.submit(list)
        scheduleAdapter.submit(list)
        emptyState.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        scheduleEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        countLabel.text = if (list.isEmpty()) "" else getString(R.string.count_set, list.size)
        countLabel.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun nextMinute(): Long {
        val c = Calendar.getInstance()
        c.add(Calendar.MINUTE, 1)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun repeatText(value: Int): String = when (value) {
        Reminder.REPEAT_DAILY -> getString(R.string.repeat_daily_short)
        Reminder.REPEAT_WEEKDAYS -> getString(R.string.repeat_weekdays_short)
        Reminder.REPEAT_WEEKLY -> getString(R.string.repeat_weekly_short)
        else -> getString(R.string.repeat_once)
    }

    private fun applySystemBars() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night
    }

    private fun applyEdgeToEdgeInsets() {
        val baseTop = rootContainer.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            rootContainer.setPadding(
                rootContainer.paddingLeft,
                baseTop + bars.top,
                rootContainer.paddingRight,
                0
            )
            bottomNav.setPadding(
                bottomNav.paddingLeft,
                bottomNav.paddingTop,
                bottomNav.paddingRight,
                bars.bottom
            )
            insets
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED

    private fun maybeRequestInitialNotificationPermission() {
        if (!needsNotificationPermission()) return
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ASKED_NOTIF, false)) {
            prefs.edit().putBoolean(KEY_ASKED_NOTIF, true).apply()
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun showNotificationsOffSnackbar(messageRes: Int = R.string.msg_notif_needed_snackbar) {
        Snackbar.make(rootContainer, messageRes, Snackbar.LENGTH_LONG)
            .setAction(R.string.action_open_settings) {
                try {
                    startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    )
                } catch (_: Exception) {
                }
            }
            .show()
    }

    companion object {
        private const val PREFS_NAME = "remember_prefs"
        private const val KEY_ASKED_NOTIF = "asked_notif"
    }
}
