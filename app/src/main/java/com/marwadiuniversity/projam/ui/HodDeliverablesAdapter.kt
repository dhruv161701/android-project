package com.marwadiuniversity.projam.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ProjectDeliverable

class HodDeliverablesAdapter(
    private val onEditClick: (ProjectDeliverable) -> Unit,
    private val onArchiveClick: (ProjectDeliverable) -> Unit
) : ListAdapter<ProjectDeliverable, HodDeliverablesAdapter.DeliverableViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DeliverableViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_hod_deliverable, parent, false)
        return DeliverableViewHolder(view)
    }

    override fun onBindViewHolder(holder: DeliverableViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class DeliverableViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_hod_deliverable_title)
        private val tvStatusBadge: TextView = itemView.findViewById(R.id.tv_hod_deliverable_status_badge)
        private val tvDesc: TextView = itemView.findViewById(R.id.tv_hod_deliverable_desc)
        private val tvMeta: TextView = itemView.findViewById(R.id.tv_hod_deliverable_meta)
        private val btnArchive: MaterialButton = itemView.findViewById(R.id.btn_hod_deliverable_archive)
        private val btnEdit: MaterialButton = itemView.findViewById(R.id.btn_hod_deliverable_edit)

        fun bind(deliverable: ProjectDeliverable) {
            tvTitle.text = deliverable.title
            tvDesc.text = deliverable.description ?: deliverable.submissionInstructions ?: ""

            val reqStr = if (deliverable.isRequired) "Required" else "Optional"
            val formatsStr = deliverable.allowedFormats.joinToString(", ") { it.uppercase() }
            tvMeta.text = "Due: ${deliverable.dueDate} • $reqStr • Max ${deliverable.maxFileSizeMb} MB • Formats: $formatsStr"

            val statusStr = deliverable.status.lowercase()
            tvStatusBadge.text = deliverable.status.uppercase()

            when (statusStr) {
                "published" -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_published)
                    tvStatusBadge.setTextColor(ContextCompat.getColor(itemView.context, R.color.secondary_deep_olive))
                    btnArchive.visibility = View.VISIBLE
                    btnArchive.text = "Archive"
                }
                "draft" -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_badge)
                    tvStatusBadge.setTextColor(ContextCompat.getColor(itemView.context, R.color.muted_text))
                    btnArchive.visibility = View.VISIBLE
                    btnArchive.text = "Publish"
                }
                "archived" -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_badge)
                    tvStatusBadge.setTextColor(Color.parseColor("#9E9E9E"))
                    btnArchive.visibility = View.GONE
                }
                else -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_badge)
                    tvStatusBadge.setTextColor(ContextCompat.getColor(itemView.context, R.color.muted_text))
                    btnArchive.visibility = View.VISIBLE
                }
            }

            btnEdit.setOnClickListener { onEditClick(deliverable) }
            btnArchive.setOnClickListener { onArchiveClick(deliverable) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ProjectDeliverable>() {
        override fun areItemsTheSame(oldItem: ProjectDeliverable, newItem: ProjectDeliverable): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ProjectDeliverable, newItem: ProjectDeliverable): Boolean =
            oldItem == newItem
    }
}
