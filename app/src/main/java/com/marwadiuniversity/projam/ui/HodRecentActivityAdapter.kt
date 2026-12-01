package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.HodRecentActivityItem

class HodRecentActivityAdapter(
    private var items: List<HodRecentActivityItem> = emptyList()
) : RecyclerView.Adapter<HodRecentActivityAdapter.ViewHolder>() {

    fun updateList(newItems: List<HodRecentActivityItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_hod_recent_activity,
            parent,
            false
        )
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_activity_title)
        private val tvDesc: TextView = itemView.findViewById(R.id.tv_activity_desc)
        private val tvTime: TextView = itemView.findViewById(R.id.tv_activity_time)

        fun bind(item: HodRecentActivityItem) {
            tvTitle.text = item.title
            tvDesc.text = item.description
            tvTime.text = item.formattedTime
        }
    }
}
