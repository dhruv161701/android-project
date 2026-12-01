package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.AnnouncementItem

class AnnouncementsAdapter(
    private val onItemClick: (AnnouncementItem) -> Unit
) : ListAdapter<AnnouncementItem, AnnouncementsAdapter.AnnouncementViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AnnouncementViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_announcement_card, parent, false)
        return AnnouncementViewHolder(view)
    }

    override fun onBindViewHolder(holder: AnnouncementViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class AnnouncementViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvCategory: TextView = itemView.findViewById(R.id.tv_announcement_category)
        private val tvAudience: TextView = itemView.findViewById(R.id.tv_announcement_audience)
        private val tvDate: TextView = itemView.findViewById(R.id.tv_announcement_date)
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_announcement_title)
        private val tvSnippet: TextView = itemView.findViewById(R.id.tv_announcement_snippet)
        private val tvAuthor: TextView = itemView.findViewById(R.id.tv_announcement_author)
        private val tvReadStatus: TextView = itemView.findViewById(R.id.tv_announcement_read_status)

        fun bind(item: AnnouncementItem) {
            tvCategory.text = item.formattedCategory
            tvAudience.text = item.formattedAudience
            tvDate.text = item.publishedAt ?: item.createdAt
            tvTitle.text = item.title
            tvSnippet.text = item.message
            tvAuthor.text = item.authorName ?: (item.departmentName ?: "Department Office")

            if (item.isRead) {
                tvReadStatus.visibility = View.GONE
            } else {
                tvReadStatus.visibility = View.VISIBLE
                tvReadStatus.text = "New"
            }

            itemView.setOnClickListener { onItemClick(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<AnnouncementItem>() {
        override fun areItemsTheSame(oldItem: AnnouncementItem, newItem: AnnouncementItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: AnnouncementItem, newItem: AnnouncementItem): Boolean {
            return oldItem == newItem
        }
    }
}
