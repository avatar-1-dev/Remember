package com.avatar1dev.remember

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.materialswitch.MaterialSwitch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ReminderAdapter(
    private val onEdit: (Reminder) -> Unit,
    private val onDelete: (Reminder) -> Unit,
    private val onToggle: (Reminder, Boolean) -> Unit,
    private val onStar: (Reminder) -> Unit
) : RecyclerView.Adapter<ReminderAdapter.Holder>() {

    private val items = mutableListOf<Reminder>()
    private val timeFmt = SimpleDateFormat("h:mm", Locale.getDefault())
    private val periodFmt = SimpleDateFormat("a", Locale.getDefault())
    private val dayFmt = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())

    fun submit(list: List<Reminder>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = items.size
            override fun getNewListSize(): Int = list.size
            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                items[oldItemPosition].id == list[newItemPosition].id
            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                items[oldItemPosition] == list[newItemPosition]
        })
        items.clear()
        items.addAll(list)
        diff.dispatchUpdatesTo(this)
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_reminder, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        val date = Date(item.at)
        holder.timeText.text = timeFmt.format(date)
        holder.periodText.text = periodFmt.format(date)
        holder.titleText.text = item.title
        holder.titleText.alpha = if (item.enabled) 1f else 0.5f

        holder.badgePhoneIcon.visibility = if (item.alertType == Reminder.ALERT_CALL) View.VISIBLE else View.GONE
        holder.subLabel.visibility = if (position == 0 && item.enabled && item.alertType == Reminder.ALERT_CALL) View.VISIBLE else View.GONE

        holder.chipSchedule.text = repeatShortLabel(context, item.repeat).ifEmpty { "Once" }
        holder.chipCategory.text = item.category.ifEmpty { "General" }
        holder.chipAlert.text = if (item.alertType == Reminder.ALERT_CALL) "Call" else "Alarm"
        holder.chipDate.text = dayLabel(context, item.at)

        holder.toggleSwitch.setOnCheckedChangeListener(null)
        holder.toggleSwitch.isChecked = item.enabled
        holder.toggleSwitch.setOnCheckedChangeListener { _, checked -> onToggle(item, checked) }

        holder.deleteButton.setOnClickListener { onDelete(item) }
        holder.overflowButton.setOnClickListener { v ->
            val popup = PopupMenu(context, v)
            popup.menu.add(0, 1, 0, context.getString(R.string.form_edit_reminder))
            popup.menu.add(0, 2, 1, if (item.starred) "Unstar" else "Star")
            popup.menu.add(0, 3, 2, context.getString(R.string.action_delete))
            popup.setOnMenuItemClickListener { mi ->
                when (mi.itemId) {
                    1 -> { onEdit(item); true }
                    2 -> { onStar(item); true }
                    3 -> { onDelete(item); true }
                    else -> false
                }
            }
            popup.show()
        }
        holder.itemView.setOnClickListener { onEdit(item) }
    }

    private fun repeatShortLabel(context: Context, repeat: Int): String = when (repeat) {
        Reminder.REPEAT_DAILY -> context.getString(R.string.repeat_daily_short)
        Reminder.REPEAT_WEEKDAYS -> context.getString(R.string.repeat_weekdays_short)
        Reminder.REPEAT_WEEKLY -> context.getString(R.string.repeat_weekly_short)
        else -> ""
    }

    private fun dayLabel(context: Context, at: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = at }
        val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        val dayDiff = if (sameYear) target.get(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR) else 99
        return when (dayDiff) {
            0 -> context.getString(R.string.day_today)
            1 -> context.getString(R.string.day_tomorrow)
            -1 -> context.getString(R.string.day_yesterday)
            else -> dayFmt.format(Date(at))
        }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val timeText: TextView = view.findViewById(R.id.timeText)
        val periodText: TextView = view.findViewById(R.id.periodText)
        val titleText: TextView = view.findViewById(R.id.titleText)
        val subLabel: TextView = view.findViewById(R.id.subLabel)
        val badgePhoneIcon: ImageView = view.findViewById(R.id.badgePhoneIcon)
        val chipSchedule: TextView = view.findViewById(R.id.chipSchedule)
        val chipCategory: TextView = view.findViewById(R.id.chipCategory)
        val chipAlert: TextView = view.findViewById(R.id.chipAlert)
        val chipDate: TextView = view.findViewById(R.id.chipDate)
        val toggleSwitch: MaterialSwitch = view.findViewById(R.id.toggleSwitch)
        val overflowButton: ImageButton = view.findViewById(R.id.overflowButton)
        val deleteButton: ImageButton = view.findViewById(R.id.deleteButton)
    }
}
