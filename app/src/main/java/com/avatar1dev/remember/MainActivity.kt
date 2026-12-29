package com.avatar1dev.remember

import android.Manifest
import android.animation.ValueAnimator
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
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var rootContainer: View
    private lateinit var formCard: ViewGroup
    private lateinit var listView: RecyclerView
    private lateinit var adapter: ReminderAdapter
    private lateinit var emptyState: View
    private lateinit var countLabel: TextView
    private lateinit var titleInput: EditText
    private lateinit var timeLabel: TextView
    private lateinit var repeatLabel: TextView
    private lateinit var formLabel: TextView
    private lateinit var cancelEdit: TextView
    private lateinit var addButton: MaterialButton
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
        // Material You colors from the wallpaper on Android 12 and newer.
        if (AppPrefs.dynamicColor(this)) DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        formCard = findViewById(R.id.formCard)
        listView = findViewById(R.id.listView)
        emptyState = findViewById(R.id.emptyState)
        countLabel = findViewById(R.id.countLabel)
        titleInput = findViewById(R.id.titleInput)
        timeLabel = findViewById(R.id.timeLabel)
        repeatLabel = findViewById(R.id.repeatLabel)
        formLabel = findViewById(R.id.formLabel)
        cancelEdit = findViewById(R.id.cancelEdit)
        addButton = findViewById(R.id.addButton)

        applySystemBars()
        applyEdgeToEdgeInsets()

        findViewById<View>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        val timeRow = findViewById<View>(R.id.timeRow)
        val repeatRow = findViewById<View>(R.id.repeatRow)

        adapter = ReminderAdapter(
            onEdit = { item -> startEdit(item) },
            onDelete = { item -> confirmDelete(item) }
        )
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = adapter

        // Add the example reminders once on first launch.
        ReminderStore.seedDefaults(this).forEach { AlarmScheduler.schedule(this, it) }

        resetForm(animate = false)

        titleInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveFromForm()
                true
            } else {
                false
            }
        }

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
            val labels = Repeats.all.map { repeatText(it) }.toTypedArray()
            val checked = Repeats.all.indexOf(chosenRepeat).coerceAtLeast(0)
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.label_repeat)
                .setSingleChoiceItems(labels, checked) { dialog, which ->
                    chosenRepeat = Repeats.all[which]
                    repeatLabel.text = repeatText(chosenRepeat)
                    dialog.dismiss()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }

        addButton.setOnClickListener { saveFromForm() }
        cancelEdit.setOnClickListener { resetForm(animate = true) }

        maybeRequestInitialNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        applySystemBars()
        refresh(animate = false)
    }

    private fun saveFromForm() {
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
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.notif_rationale_title)
                    .setMessage(R.string.notif_rationale_message)
                    .setPositiveButton(R.string.action_allow) { _, _ ->
                        pendingSave = draft
                        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    .setNegativeButton(R.string.action_save_anyway) { _, _ ->
                        commitSave(draft, notifyDenied = true)
                    }
                    .show()
                return
            }
            // Permanently denied or suppressed: still save and degrade gracefully.
            commitSave(draft, notifyDenied = true)
            return
        }

        commitSave(draft, notifyDenied = false)
    }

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
        resetForm(animate = true)
        refresh(animate = true)
        if (notifyDenied) {
            showNotificationsOffSnackbar(R.string.msg_reminder_saved_no_notif)
        }
    }

    private fun startEdit(item: Reminder) {
        animateFormChange()
        editingId = item.id
        titleInput.setText(item.title)
        titleInput.setSelection(titleInput.text.length)
        chosenAt = item.at
        chosenRepeat = item.repeat
        updateTimeLabel()
        repeatLabel.text = repeatText(chosenRepeat)
        formLabel.setText(R.string.form_edit_reminder)
        cancelEdit.visibility = View.VISIBLE
        addButton.setText(R.string.action_save_changes)
    }

    private fun resetForm(animate: Boolean) {
        if (animate) animateFormChange()
        editingId = null
        titleInput.setText("")
        chosenAt = nextMinute()
        chosenRepeat = Reminder.REPEAT_NONE
        updateTimeLabel()
        repeatLabel.text = repeatText(chosenRepeat)
        formLabel.setText(R.string.form_new_reminder)
        cancelEdit.visibility = View.GONE
        addButton.setText(R.string.action_add_reminder)
    }

    private fun animateFormChange() {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val transition = AutoTransition().apply { duration = 180L }
        TransitionManager.beginDelayedTransition(formCard, transition)
    }

    private fun updateTimeLabel() {
        timeLabel.text = fmt.format(Date(chosenAt))
    }

    private fun repeatText(repeat: Int): String = when (repeat) {
        Reminder.REPEAT_DAILY -> getString(R.string.repeat_daily)
        Reminder.REPEAT_WEEKDAYS -> getString(R.string.repeat_weekdays)
        Reminder.REPEAT_WEEKLY -> getString(R.string.repeat_weekly)
        else -> getString(R.string.repeat_once)
    }

    private fun confirmDelete(item: Reminder) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_delete_title)
            .setMessage(item.title)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                AlarmScheduler.cancel(this, item.id)
                ReminderStore.remove(this, item.id)
                if (editingId == item.id) resetForm(animate = true)
                refresh(animate = true)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun refresh(animate: Boolean) {
        val list = ReminderStore.load(this).sortedBy { it.at }
        adapter.submit(list)
        val isEmpty = list.isEmpty()

        countLabel.visibility = if (isEmpty) View.GONE else View.VISIBLE
        if (!isEmpty) {
            countLabel.text = getString(R.string.count_set, list.size)
        }

        val showEmpty = isEmpty
        if (animate && ValueAnimator.areAnimatorsEnabled()) {
            val target = if (showEmpty) emptyState else listView
            val other = if (showEmpty) listView else emptyState
            if (target.visibility != View.VISIBLE) {
                other.animate().cancel()
                other.alpha = 1f
                other.visibility = View.GONE
                target.alpha = 0f
                target.translationY = 12f
                target.visibility = View.VISIBLE
                target.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220L)
                    .start()
            }
        } else {
            emptyState.animate().cancel()
            listView.animate().cancel()
            emptyState.alpha = 1f
            emptyState.translationY = 0f
            listView.alpha = 1f
            listView.translationY = 0f
            emptyState.visibility = if (showEmpty) View.VISIBLE else View.GONE
            listView.visibility = if (showEmpty) View.GONE else View.VISIBLE
        }
    }

    private fun nextMinute(): Long {
        val c = Calendar.getInstance()
        c.add(Calendar.MINUTE, 1)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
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
        val baseStart = rootContainer.paddingStart
        val baseTop = rootContainer.paddingTop
        val baseEnd = rootContainer.paddingEnd
        val baseListBottom = listView.paddingBottom
        val baseEmptyBottom = emptyState.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            rootContainer.setPaddingRelative(
                baseStart + bars.left,
                baseTop + bars.top,
                baseEnd + bars.right,
                0
            )
            listView.setPadding(
                listView.paddingLeft,
                listView.paddingTop,
                listView.paddingRight,
                baseListBottom + bars.bottom
            )
            emptyState.setPadding(
                emptyState.paddingLeft,
                emptyState.paddingTop,
                emptyState.paddingRight,
                baseEmptyBottom + bars.bottom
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
