package com.avatar1dev.remember

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ReminderAdapter(
    private val onEdit: (Reminder) -> Unit,
    private val onDelete: (Reminder) -> Unit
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
        val time = timeFmt.format(date) + " " + periodFmt.format(date)
        holder.timeText.text = timeFmt.format(date)
        holder.periodText.text = periodFmt.format(date)
        holder.titleText.text = item.title
        var detail = dayLabel(context, item.at) + " · " + time
        val repeatText = repeatShortLabel(context, item.repeat)
        if (repeatText.isNotEmpty()) {
            detail += " · $repeatText"
            holder.repeatIcon.visibility = View.VISIBLE
        } else {
            holder.repeatIcon.visibility = View.GONE
        }
        holder.dateText.text = detail
        holder.deleteButton.setOnClickListener { onDelete(item) }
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
        val repeatIcon: ImageView = view.findViewById(R.id.repeatIcon)
        val dateText: TextView = view.findViewById(R.id.dateText)
        val deleteButton: ImageButton = view.findViewById(R.id.deleteButton)
    }
}
