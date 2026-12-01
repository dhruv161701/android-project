package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.AuditLogItem

class AuditLogsAdapter(
    private val onItemClick: (AuditLogItem) -> Unit
) : ListAdapter<AuditLogItem, AuditLogsAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_audit_log, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvAuditActionBadge: TextView = itemView.findViewById(R.id.tv_audit_action_badge)
        private val tvAuditTimestamp: TextView = itemView.findViewById(R.id.tv_audit_timestamp)
        private val tvAuditActor: TextView = itemView.findViewById(R.id.tv_audit_actor)
        private val tvAuditTarget: TextView = itemView.findViewById(R.id.tv_audit_target)
        private val tvAuditDetails: TextView = itemView.findViewById(R.id.tv_audit_details)

        fun bind(item: AuditLogItem) {
            val context = itemView.context
            tvAuditActionBadge.text = item.actionBadgeText
            tvAuditTimestamp.text = item.createdAt
            tvAuditActor.text = "${item.actorName} • ${item.actorRole}"
            val targetIdSnippet = if (!item.targetId.isNullOrBlank()) " (${item.targetId})" else ""
            tvAuditTarget.text = "Target: ${item.targetDisplayLabel}$targetIdSnippet"
            tvAuditDetails.text = item.details

            // Action badge styling
            when {
                item.action.contains("publish", ignoreCase = true) || item.action.contains("complete", ignoreCase = true) -> {
                    tvAuditActionBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_completed)
                    tvAuditActionBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                }
                item.action.contains("reject", ignoreCase = true) || item.action.contains("delete", ignoreCase = true) -> {
                    tvAuditActionBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_rejected)
                    tvAuditActionBadge.setTextColor(ContextCompat.getColor(context, R.color.error))
                }
                item.action.contains("update", ignoreCase = true) || item.action.contains("revision", ignoreCase = true) -> {
                    tvAuditActionBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_revision)
                    tvAuditActionBadge.setTextColor(ContextCompat.getColor(context, R.color.tertiary_terracotta))
                }
                else -> {
                    tvAuditActionBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_in_progress)
                    tvAuditActionBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                }
            }

            itemView.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<AuditLogItem>() {
        override fun areItemsTheSame(oldItem: AuditLogItem, newItem: AuditLogItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: AuditLogItem, newItem: AuditLogItem): Boolean {
            return oldItem == newItem
        }
    }
}
