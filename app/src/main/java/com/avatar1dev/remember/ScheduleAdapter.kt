package com.avatar1dev.remember

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ScheduleAdapter(
    private val onEdit: (Reminder) -> Unit,
    private val onDelete: (Reminder) -> Unit,
    private val onToggle: (Reminder, Boolean) -> Unit,
    private val onStar: (Reminder) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val rows = mutableListOf<Any>() // String header or Reminder

    fun submit(list: List<Reminder>) {
        rows.clear()
        val sorted = list.sortedBy { it.at }
        val dayFmt = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())
        var lastDay = ""
        for (r in sorted) {
            val d = dayFmt.format(Date(r.at))
            if (d != lastDay) {
                rows.add(d)
                lastDay = d
            }
            rows.add(r)
        }
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int =
        if (rows[position] is String) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == 0) {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_schedule_header, parent, false)
            HeaderHolder(v)
        } else {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_reminder, parent, false)
            ItemHolder(v)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is HeaderHolder -> holder.text.text = rows[position] as String
            is ItemHolder -> {
                val item = rows[position] as Reminder
                val context = holder.itemView.context
                val date = Date(item.at)
                val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                holder.timeText.text = timeFmt.format(date).split(" ").firstOrNull().orEmpty()
                holder.periodText.text = timeFmt.format(date).split(" ").getOrNull(1).orEmpty()
                holder.titleText.text = item.title
                holder.titleText.alpha = if (item.enabled) 1f else 0.5f
                holder.badgePhoneIcon.visibility = if (item.alertType == Reminder.ALERT_CALL) View.VISIBLE else View.GONE
                holder.subLabel.visibility = View.GONE
                holder.chipSchedule.text = when (item.repeat) {
                    Reminder.REPEAT_DAILY -> context.getString(R.string.repeat_daily_short)
                    Reminder.REPEAT_WEEKDAYS -> context.getString(R.string.repeat_weekdays_short)
                    Reminder.REPEAT_WEEKLY -> context.getString(R.string.repeat_weekly_short)
                    else -> "Once"
                }
                holder.chipCategory.text = item.category.ifEmpty { "General" }
                holder.chipAlert.text = if (item.alertType == Reminder.ALERT_CALL) "Call" else "Alarm"
                holder.chipDate.text = timeFmt.format(date)
                holder.toggleSwitch.setOnCheckedChangeListener(null)
                holder.toggleSwitch.isChecked = item.enabled
                holder.toggleSwitch.setOnCheckedChangeListener { _, c -> onToggle(item, c) }
                holder.deleteButton.setOnClickListener { onDelete(item) }
                holder.overflowButton.setOnClickListener { v ->
                    val popup = android.widget.PopupMenu(context, v)
                    popup.menu.add(0, 1, 0, "Edit")
                    popup.menu.add(0, 2, 1, if (item.starred) "Unstar" else "Star")
                    popup.menu.add(0, 3, 2, "Delete")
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
        }
    }

    class HeaderHolder(v: View) : RecyclerView.ViewHolder(v) {
        val text: TextView = v.findViewById(R.id.headerText)
    }

    class ItemHolder(v: View) : RecyclerView.ViewHolder(v) {
        val timeText: TextView = v.findViewById(R.id.timeText)
        val periodText: TextView = v.findViewById(R.id.periodText)
        val titleText: TextView = v.findViewById(R.id.titleText)
        val subLabel: TextView = v.findViewById(R.id.subLabel)
        val badgePhoneIcon: android.widget.ImageView = v.findViewById(R.id.badgePhoneIcon)
        val chipSchedule: TextView = v.findViewById(R.id.chipSchedule)
        val chipCategory: TextView = v.findViewById(R.id.chipCategory)
        val chipAlert: TextView = v.findViewById(R.id.chipAlert)
        val chipDate: TextView = v.findViewById(R.id.chipDate)
        val toggleSwitch: com.google.android.material.materialswitch.MaterialSwitch = v.findViewById(R.id.toggleSwitch)
        val overflowButton: android.widget.ImageButton = v.findViewById(R.id.overflowButton)
        val deleteButton: android.widget.ImageButton = v.findViewById(R.id.deleteButton)
    }
}