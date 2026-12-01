package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.AnnouncementItem

class HodAnnouncementsAdapter(
    private val onPublishClick: (AnnouncementItem) -> Unit,
    private val onEditClick: (AnnouncementItem) -> Unit,
    private val onArchiveClick: (AnnouncementItem) -> Unit,
    private val onItemClick: (AnnouncementItem) -> Unit
) : ListAdapter<AnnouncementItem, HodAnnouncementsAdapter.HodAnnouncementViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HodAnnouncementViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_hod_announcement_card, parent, false)
        return HodAnnouncementViewHolder(view)
    }

    override fun onBindViewHolder(holder: HodAnnouncementViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class HodAnnouncementViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvStatusBadge: TextView = itemView.findViewById(R.id.tv_status_badge)
        private val tvCategoryBadge: TextView = itemView.findViewById(R.id.tv_category_badge)
        private val tvAudienceBadge: TextView = itemView.findViewById(R.id.tv_audience_badge)
        private val tvDate: TextView = itemView.findViewById(R.id.tv_date)
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_title)
        private val tvSnippet: TextView = itemView.findViewById(R.id.tv_snippet)
        private val btnPublish: Button = itemView.findViewById(R.id.btn_publish)
        private val btnEdit: Button = itemView.findViewById(R.id.btn_edit)
        private val btnArchive: Button = itemView.findViewById(R.id.btn_archive)

        fun bind(item: AnnouncementItem) {
            tvTitle.text = item.title
            tvSnippet.text = item.message
            tvDate.text = item.publishedAt ?: item.createdAt
            tvCategoryBadge.text = item.formattedCategory
            tvAudienceBadge.text = item.formattedAudience

            when {
                item.isPublished -> {
                    tvStatusBadge.text = "Published"
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_published)
                    tvStatusBadge.setTextColor(0xFF3F5F45.toInt())
                    btnPublish.visibility = View.GONE
                    btnEdit.visibility = View.GONE
                    btnArchive.visibility = View.VISIBLE
                }
                item.isDraft -> {
                    tvStatusBadge.text = "Draft"
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_draft)
                    tvStatusBadge.setTextColor(0xFF6B665D.toInt())
                    btnPublish.visibility = View.VISIBLE
                    btnEdit.visibility = View.VISIBLE
                    btnArchive.visibility = View.VISIBLE
                }
                item.isArchived -> {
                    tvStatusBadge.text = "Archived"
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_archived)
                    tvStatusBadge.setTextColor(0xFF6B665D.toInt())
                    btnPublish.visibility = View.GONE
                    btnEdit.visibility = View.GONE
                    btnArchive.visibility = View.GONE
                }
            }

            btnPublish.setOnClickListener { onPublishClick(item) }
            btnEdit.setOnClickListener { onEditClick(item) }
            btnArchive.setOnClickListener { onArchiveClick(item) }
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
