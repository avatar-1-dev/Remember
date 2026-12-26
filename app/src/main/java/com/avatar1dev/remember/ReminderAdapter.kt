package com.avatar1dev.remember

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ReminderAdapter(private val onDelete: (Reminder) -> Unit) :
    RecyclerView.Adapter<ReminderAdapter.Holder>() {

    private val items = mutableListOf<Reminder>()
    private val timeFmt = SimpleDateFormat("h:mm", Locale.getDefault())
    private val periodFmt = SimpleDateFormat("a", Locale.getDefault())
    private val dayFmt = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())

    fun submit(list: List<Reminder>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_reminder, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val date = Date(item.at)
        holder.timeText.text = timeFmt.format(date)
        holder.periodText.text = periodFmt.format(date)
        holder.titleText.text = item.title
        holder.dateText.text = holder.dateText.context.getString(R.string.app_name).let { "" } + dayLabel(item.at) + " - " + timeFmt.format(date) + " " + periodFmt.format(date)
        holder.deleteButton.setOnClickListener { onDelete(item) }
        holder.itemView.setOnLongClickListener {
            onDelete(item)
            true
        }
    }

    private fun dayLabel(at: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = at }
        val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        val dayDiff = if (sameYear) target.get(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR) else 99
        return when (dayDiff) {
            0 -> "Today"
            1 -> "Tomorrow"
            -1 -> "Yesterday"
            else -> dayFmt.format(Date(at))
        }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val timeText: TextView = view.findViewById(R.id.timeText)
        val periodText: TextView = view.findViewById(R.id.periodText)
        val titleText: TextView = view.findViewById(R.id.titleText)
        val dateText: TextView = view.findViewById(R.id.dateText)
        val deleteButton: ImageButton = view.findViewById(R.id.deleteButton)
    }
}
