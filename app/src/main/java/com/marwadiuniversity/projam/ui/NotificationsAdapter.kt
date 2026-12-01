package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.NotificationCategory
import com.marwadiuniversity.projam.model.NotificationItem

class NotificationsAdapter(
    private val onItemClick: (NotificationItem) -> Unit,
    private val onArchiveClick: (NotificationItem) -> Unit
) : ListAdapter<NotificationItem, NotificationsAdapter.NotificationViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotificationViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_notification_card, parent, false)
        return NotificationViewHolder(view)
    }

    override fun onBindViewHolder(holder: NotificationViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class NotificationViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val viewUnreadDot: View = itemView.findViewById(R.id.view_unread_dot)
        private val ivCategoryIcon: ImageView = itemView.findViewById(R.id.iv_category_icon)
        private val tvCategoryBadge: TextView = itemView.findViewById(R.id.tv_category_badge)
        private val tvTimestamp: TextView = itemView.findViewById(R.id.tv_timestamp)
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_title)
        private val tvMessage: TextView = itemView.findViewById(R.id.tv_message)
        private val tvSender: TextView = itemView.findViewById(R.id.tv_sender)
        private val btnArchive: ImageButton = itemView.findViewById(R.id.btn_archive)

        fun bind(item: NotificationItem) {
            viewUnreadDot.visibility = if (!item.isRead) View.VISIBLE else View.GONE
            tvTitle.text = item.title
            tvMessage.text = item.message
            tvTimestamp.text = item.createdAt
            tvCategoryBadge.text = item.categoryEnum.displayLabel

            val senderText = if (!item.senderName.isNullOrBlank()) {
                "From: ${item.senderName}"
            } else if (!item.entityType.isNullOrBlank()) {
                "Ref: ${item.entityType.replaceFirstChar { it.uppercase() }}"
            } else {
                "Projam Alert"
            }
            tvSender.text = senderText

            val iconRes = when (item.categoryEnum) {
                NotificationCategory.TEAM_INVITATION, NotificationCategory.TEAM_ACTIVITY -> R.drawable.ic_team
                NotificationCategory.CHAT -> R.drawable.ic_chat
                NotificationCategory.GUIDE_UPDATE -> R.drawable.ic_school
                NotificationCategory.MEETING_UPDATE -> R.drawable.ic_calendar
                NotificationCategory.REVIEW_SCHEDULE -> R.drawable.ic_access_time
                NotificationCategory.EVALUATION_UPDATE -> R.drawable.ic_verified
                NotificationCategory.ANNOUNCEMENT -> R.drawable.ic_campaign
                else -> R.drawable.ic_notifications
            }
            ivCategoryIcon.setImageResource(iconRes)

            itemView.setOnClickListener { onItemClick(item) }
            btnArchive.setOnClickListener { onArchiveClick(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<NotificationItem>() {
        override fun areItemsTheSame(oldItem: NotificationItem, newItem: NotificationItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: NotificationItem, newItem: NotificationItem): Boolean {
            return oldItem == newItem
        }
    }
}
