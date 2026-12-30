package com.avatar1dev.remember

import android.Manifest
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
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
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Night Call main screen: Today (countdown + later today), All (by day) and Settings.
class MainActivity : AppCompatActivity() {
    private lateinit var rootContainer: View
    private lateinit var homeContainer: View
    private lateinit var allContainer: View
    private lateinit var settingsContainer: View
    private lateinit var listView: RecyclerView
    private lateinit var scheduleListView: RecyclerView
    private lateinit var adapter: ReminderAdapter
    private lateinit var allAdapter: ReminderAdapter
    private lateinit var emptyState: View
    private lateinit var emptyTitle: TextView
    private lateinit var emptySubtitle: TextView
    private lateinit var todayLabel: TextView
    private lateinit var nextEyebrow: TextView
    private lateinit var countdownText: TextView
    private lateinit var nextTitle: TextView
    private lateinit var nextMeta: TextView
    private lateinit var countLabel: TextView
    private lateinit var scheduleEmpty: View
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var fabAdd: FloatingActionButton

    private lateinit var dynamicColorSwitch: MaterialSwitch
    private lateinit var dynamicColorSummary: TextView
    private lateinit var voiceStatus: TextView
    private lateinit var voiceDropdown: MaterialAutoCompleteTextView
    private lateinit var testVoiceButton: MaterialButton
    private lateinit var ttsSettingsButton: MaterialButton
    private lateinit var popupCard: ViewGroup
    private lateinit var popupStatus: TextView
    private lateinit var popupSettingsButton: MaterialButton
    private lateinit var popupNote: TextView
    private lateinit var notifStatus: TextView
    private lateinit var notifSettingsButton: MaterialButton
    private lateinit var versionLabel: TextView
    private lateinit var themeGroup: MaterialButtonToggleGroup
    private lateinit var themeAuto: MaterialButton
    private lateinit var themeLight: MaterialButton
    private lateinit var themeDark: MaterialButton

    private var currentTab = 0
    private var chosenAt: Long = 0L
    private var chosenRepeat: Int = Reminder.REPEAT_NONE
    private var chosenAlert: String = Reminder.ALERT_CALL
    private var editingId: Long? = null
    private var pendingSave: PendingSave? = null
    private var pendingDialog: BottomSheetDialog? = null
    private var nextTargetAt: Long = 0L

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSample: String? = null
    private var realVoices: List<RealVoice> = emptyList()

    private val fmt = SimpleDateFormat("EEE, dd MMM, HH:mm", Locale.getDefault())
    private val clockFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dayShortFmt = SimpleDateFormat("EEE", Locale.getDefault())

    private val tickHandler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateCountdown()
            tickHandler.postDelayed(this, 1000L)
        }
    }

    private data class PendingSave(
        val title: String,
        val at: Long,
        val repeat: Int,
        val alertType: String,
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
        super.onCreate(savedInstanceState)
        if (AppPrefs.dynamicColor(this)) DynamicColors.applyToActivityIfAvailable(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        homeContainer = findViewById(R.id.homeContainer)
        allContainer = findViewById(R.id.allContainer)
        settingsContainer = findViewById(R.id.settingsContainer)
        listView = findViewById(R.id.listView)
        scheduleListView = findViewById(R.id.scheduleListView)
        emptyState = findViewById(R.id.emptyState)
        emptyTitle = findViewById(R.id.emptyTitle)
        emptySubtitle = findViewById(R.id.emptySubtitle)
        todayLabel = findViewById(R.id.todayLabel)
        nextEyebrow = findViewById(R.id.nextEyebrow)
        countdownText = findViewById(R.id.countdownText)
        nextTitle = findViewById(R.id.nextTitle)
        nextMeta = findViewById(R.id.nextMeta)
        countLabel = findViewById(R.id.countLabel)
        scheduleEmpty = findViewById(R.id.scheduleEmpty)
        bottomNav = findViewById(R.id.bottomNav)
        fabAdd = findViewById(R.id.fabAdd)

        dynamicColorSwitch = findViewById(R.id.dynamicColorSwitch)
        dynamicColorSummary = findViewById(R.id.dynamicColorSummary)
        voiceStatus = findViewById(R.id.voiceStatus)
        voiceDropdown = findViewById(R.id.voiceDropdown)
        testVoiceButton = findViewById(R.id.testVoiceButton)
        ttsSettingsButton = findViewById(R.id.ttsSettingsButton)
        popupCard = findViewById(R.id.popupCard)
        popupStatus = findViewById(R.id.popupStatus)
        popupSettingsButton = findViewById(R.id.popupSettingsButton)
        popupNote = findViewById(R.id.popupNote)
        notifStatus = findViewById(R.id.notifStatus)
        notifSettingsButton = findViewById(R.id.notifSettingsButton)
        versionLabel = findViewById(R.id.versionLabel)
        themeGroup = findViewById(R.id.themeGroup)
        themeAuto = findViewById(R.id.themeAuto)
        themeLight = findViewById(R.id.themeLight)
        themeDark = findViewById(R.id.themeDark)

        applySystemBars()
        applyEdgeToEdgeInsets()

        adapter = ReminderAdapter(
            this,
            showAlert = false,
            onEdit = { item -> showReminderSheet(item) },
            onDelete = { item -> confirmDelete(item) },
            onToggle = { item, checked -> toggleReminder(item, checked) },
            onStar = { item -> starReminder(item) }
        )
        allAdapter = ReminderAdapter(
            this,
            showAlert = true,
            onEdit = { item -> showReminderSheet(item) },
            onDelete = { item -> confirmDelete(item) },
            onToggle = { item, checked -> toggleReminder(item, checked) },
            onStar = { item -> starReminder(item) }
        )
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = adapter
        scheduleListView.layoutManager = LinearLayoutManager(this)
        scheduleListView.adapter = allAdapter

        fabAdd.setOnClickListener { showReminderSheet(null) }

        // ALERTS
        popupSettingsButton.setOnClickListener { openFullScreenSettings() }
        notifSettingsButton.setOnClickListener { openNotificationSettings() }

        // VOICE
        voiceDropdown.setOnItemClickListener { _, _, position, _ ->
            val voice = realVoices.getOrNull(position) ?: return@setOnItemClickListener
            AppPrefs.setVoice(this, voice.name, voice.isFemale)
        }
        testVoiceButton.setOnClickListener { testVoice() }
        ttsSettingsButton.setOnClickListener { openPhoneVoiceSettings() }

        // APPEARANCE
        val canDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        dynamicColorSwitch.isEnabled = canDynamic
        dynamicColorSwitch.isChecked = canDynamic && AppPrefs.dynamicColor(this)
        if (!canDynamic) {
            dynamicColorSummary.setText(R.string.summary_dynamic_color_unavailable)
        }
        dynamicColorSwitch.setOnCheckedChangeListener { _, on ->
            AppPrefs.setDynamicColor(this, on)
            recreate()
        }
        when (AppPrefs.themeMode(this)) {
            AppPrefs.THEME_LIGHT -> themeGroup.check(R.id.themeLight)
            AppPrefs.THEME_DARK -> themeGroup.check(R.id.themeDark)
            else -> themeGroup.check(R.id.themeAuto)
        }
        themeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val mode = when (checkedId) {
                R.id.themeLight -> AppPrefs.THEME_LIGHT
                R.id.themeDark -> AppPrefs.THEME_DARK
                else -> AppPrefs.THEME_AUTO
            }
            if (mode != AppPrefs.themeMode(this)) {
                AppPrefs.setThemeMode(this, mode)
                RememberApp.applyTheme(this)
            }
        }

        // ABOUT
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        } catch (_: Exception) {
            ""
        }
        versionLabel.text = version

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_today -> showTab(0)
                R.id.nav_all -> showTab(1)
                R.id.nav_settings -> showTab(2)
                else -> false
            }
        }
        showTab(0)

        maybeRequestInitialNotificationPermission()
    }

    private fun showTab(index: Int): Boolean {
        currentTab = index
        homeContainer.visibility = if (index == 0) View.VISIBLE else View.GONE
        allContainer.visibility = if (index == 1) View.VISIBLE else View.GONE
        settingsContainer.visibility = if (index == 2) View.VISIBLE else View.GONE
        fabAdd.visibility = if (index == 2) View.GONE else View.VISIBLE
        if (index == 2) {
            refreshCallStatus()
            initTts()
        }
        refresh(animate = false)
        return true
    }

    override fun onResume() {
        super.onResume()
        applySystemBars()
        if (currentTab == 2) refreshCallStatus()
        refresh(animate = false)
        tickHandler.removeCallbacks(ticker)
        tickHandler.post(ticker)
    }

    override fun onPause() {
        tickHandler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroy() {
        tickHandler.removeCallbacks(ticker)
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun showReminderSheet(item: Reminder?) {
        editingId = item?.id
        chosenAt = item?.at ?: nextMinute()
        chosenRepeat = item?.repeat ?: Reminder.REPEAT_NONE
        chosenAlert = item?.alertType ?: Reminder.ALERT_CALL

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
        val alertGroup = dialog.findViewById<MaterialButtonToggleGroup>(R.id.sheetAlertGroup)!!

        titleView.setText(if (item == null) R.string.form_new_reminder else R.string.form_edit_reminder)
        titleInput.setText(item?.title.orEmpty())
        titleInput.setSelection(titleInput.text.length)
        timeLabel.text = fmt.format(Date(chosenAt))
        repeatLabel.text = repeatText(chosenRepeat)
        saveButton.setText(if (item == null) R.string.action_add_reminder else R.string.action_save_changes)
        alertGroup.check(if (chosenAlert == Reminder.ALERT_ALARM) R.id.sheetAlertAlarm else R.id.sheetAlertCall)
        alertGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                chosenAlert = if (checkedId == R.id.sheetAlertAlarm) Reminder.ALERT_ALARM else Reminder.ALERT_CALL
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
        val draft = PendingSave(title, chosenAt, chosenRepeat, chosenAlert, editingId)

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

    private fun commitSave(draft: PendingSave, notifyDenied: Boolean) {
        val id = draft.editingId
        if (id != null) {
            val old = ReminderStore.find(this, id)
            if (old != null) {
                AlarmScheduler.cancel(this, id)
                val updated = old.copy(
                    title = draft.title,
                    at = draft.at,
                    repeat = draft.repeat,
                    alertType = draft.alertType,
                    snoozeAt = 0L
                )
                ReminderStore.update(this, updated)
                AlarmScheduler.schedule(this, updated)
                if (!notifyDenied) {
                    Toast.makeText(this, R.string.msg_reminder_saved, Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            val r = ReminderStore.add(this, draft.title, draft.at, draft.repeat, draft.alertType)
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

    private fun toggleReminder(item: Reminder, checked: Boolean) {
        val old = ReminderStore.find(this, item.id) ?: return
        val updated = old.copy(enabled = checked)
        ReminderStore.update(this, updated)
        if (checked) AlarmScheduler.schedule(this, updated) else AlarmScheduler.cancel(this, updated.id)
        refresh(animate = true)
    }

    private fun starReminder(item: Reminder) {
        val old = ReminderStore.find(this, item.id) ?: return
        ReminderStore.update(this, old.copy(starred = !old.starred))
        refresh(animate = true)
    }

    private fun refresh(animate: Boolean) {
        val all = ReminderStore.load(this).sortedBy { it.at }
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val todayStart = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayEnd = todayStart + DAY_MILLIS

        val next = all.firstOrNull { it.enabled && it.at >= now }
        nextTargetAt = next?.at ?: 0L

        // TODAY: countdown header + reminders later today (without the next one).
        if (next != null) {
            nextEyebrow.setText(
                if (next.alertType == Reminder.ALERT_ALARM) R.string.label_next_alarm else R.string.label_next_call
            )
            countdownText.visibility = View.VISIBLE
            nextTitle.text = next.title
            val prefix = if (next.at >= todayEnd) dayShortFmt.format(Date(next.at)) + " · " else ""
            nextMeta.text = prefix + metaFor(next)
        } else {
            nextEyebrow.setText(R.string.label_next_call)
            countdownText.visibility = View.GONE
            nextTitle.setText(R.string.empty_title)
            nextMeta.setText(R.string.empty_subtitle)
        }
        updateCountdown()

        val laterToday = all.filter { it.at >= now && it.at < todayEnd && it.id != next?.id }
        adapter.submitFlat(laterToday)
        todayLabel.visibility = if (laterToday.isEmpty()) View.GONE else View.VISIBLE
        emptyState.visibility = if (laterToday.isEmpty()) View.VISIBLE else View.GONE
        if (laterToday.isEmpty()) {
            if (all.isEmpty()) {
                emptyTitle.setText(R.string.empty_title)
                emptySubtitle.setText(R.string.empty_subtitle)
            } else {
                emptyTitle.setText(R.string.today_empty_title)
                emptySubtitle.setText(R.string.today_empty_subtitle)
            }
        }

        // ALL: grouped by day.
        allAdapter.submitSectioned(all)
        scheduleEmpty.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        countLabel.text = when {
            all.isEmpty() -> ""
            all.size == 1 -> getString(R.string.count_one_reminder)
            else -> getString(R.string.count_reminders, all.size)
        }

        // Re-sync the bottom bar if the tab was changed from code.
        val navId = when (currentTab) {
            0 -> R.id.nav_today
            1 -> R.id.nav_all
            else -> R.id.nav_settings
        }
        if (bottomNav.selectedItemId != navId) bottomNav.selectedItemId = navId
    }

    private fun updateCountdown() {
        val target = nextTargetAt
        if (target <= 0L) return
        val diff = target - System.currentTimeMillis()
        val totalMin = ((diff + 59_999L) / 60_000L).coerceAtLeast(0L)
        val h = totalMin / 60
        val m = totalMin % 60
        val main = if (h > 0) "$h h $m m" else "$m m"
        val text = SpannableStringBuilder(main)
        text.append(" ")
        val start = text.length
        text.append(getString(R.string.countdown_until, clockFmt.format(Date(target))))
        text.setSpan(RelativeSizeSpan(0.42f), start, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        countdownText.text = text
    }

    private fun metaFor(r: Reminder): String {
        val repeat = when (r.repeat) {
            Reminder.REPEAT_DAILY -> getString(R.string.repeat_daily)
            Reminder.REPEAT_WEEKDAYS -> getString(R.string.repeat_weekdays_short)
            Reminder.REPEAT_WEEKLY -> getString(R.string.repeat_weekly)
            else -> getString(R.string.repeat_once)
        }
        val alert = getString(if (r.alertType == Reminder.ALERT_ALARM) R.string.alert_alarm else R.string.alert_call)
        return repeat + " · " + alert
    }

    private fun nextMinute(): Long {
        val c = Calendar.getInstance()
        c.add(Calendar.MINUTE, 1)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun repeatText(value: Int): String = when (value) {
        Reminder.REPEAT_DAILY -> getString(R.string.repeat_daily)
        Reminder.REPEAT_WEEKDAYS -> getString(R.string.repeat_weekdays)
        Reminder.REPEAT_WEEKLY -> getString(R.string.repeat_weekly)
        else -> getString(R.string.repeat_once)
    }

    // ---- Settings: alerts ----

    private fun refreshCallStatus() {
        val newPopupOk: Boolean
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(NotificationManager::class.java)
            newPopupOk = nm?.canUseFullScreenIntent() == true
        } else {
            newPopupOk = true
        }
        val granted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        popupStatus.setText(if (newPopupOk) R.string.status_on else R.string.status_off)
        popupStatus.setTextColor(
            ContextCompat.getColor(this, if (newPopupOk) R.color.brand_primary else R.color.call_red)
        )
        popupSettingsButton.visibility = if (newPopupOk) View.GONE else View.VISIBLE
        popupNote.setText(if (newPopupOk) R.string.popup_note_on else R.string.popup_note_off)
        notifStatus.setText(if (granted) R.string.status_on else R.string.status_off)
        notifStatus.setTextColor(
            ContextCompat.getColor(this, if (granted) R.color.brand_primary else R.color.call_red)
        )
        notifSettingsButton.visibility = if (granted) View.GONE else View.VISIBLE
    }

    private fun openFullScreenSettings() {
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

    private fun openNotificationSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        } catch (_: Exception) {
        }
    }

    // ---- Settings: voice ----

    private fun initTts() {
        if (tts != null) return
        voiceStatus.setText(R.string.voice_status_loading)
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
                runOnUiThread { voiceStatus.setText(R.string.voice_status_engine_failed) }
            }
        }
    }

    private fun populateVoices() {
        val engine = tts ?: return
        realVoices = Voices.available(engine, Locale.getDefault())
        if (realVoices.isEmpty()) {
            voiceStatus.setText(R.string.voice_status_empty)
            return
        }

        val males = realVoices.count { it.gender == "Male" }
        val females = realVoices.count { it.gender == "Female" }
        voiceStatus.text = if (males + females > 0) {
            getString(R.string.voice_status_count_gender, realVoices.size, males, females)
        } else {
            getString(R.string.voice_status_count, realVoices.size)
        }

        var selected = AppPrefs.voiceName(this)
        if (realVoices.none { it.name == selected }) {
            val first = realVoices.first()
            selected = first.name
            AppPrefs.setVoice(this, first.name, first.isFemale)
        }

        val labels = realVoices.map { it.label }.toTypedArray()
        voiceDropdown.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, labels))
        val selIndex = realVoices.indexOfFirst { it.name == selected }.coerceAtLeast(0)
        voiceDropdown.setText(labels.getOrElse(selIndex) { "" }, false)
    }

    private fun testVoice() {
        val sample = getString(R.string.voice_test_sample)
        if (tts == null) {
            pendingSample = sample
            initTts()
            return
        }
        if (ttsReady && realVoices.isNotEmpty()) runTestVoice(sample) else pendingSample = sample
    }

    private fun runTestVoice(text: String) {
        val engine = tts ?: return
        val name = AppPrefs.voiceName(this).ifEmpty { realVoices.firstOrNull()?.name ?: "" }
        val female = realVoices.firstOrNull { it.name == name }?.isFemale ?: AppPrefs.voiceFemale(this)
        Voices.apply(engine, name, female)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice_test_" + System.currentTimeMillis())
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

    // ---- System bars / insets ----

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
                bars.left,
                baseTop + bars.top,
                bars.right,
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
            .setAction(R.string.action_open_settings) { openNotificationSettings() }
            .show()
    }

    companion object {
        private const val PREFS_NAME = "remember_prefs"
        private const val KEY_ASKED_NOTIF = "asked_notif"
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    }
}
