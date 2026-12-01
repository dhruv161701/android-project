package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.OverdueSubmissionItem

class OverdueDeliverablesAdapter(
    private val onItemClick: ((OverdueSubmissionItem) -> Unit)? = null
) : ListAdapter<OverdueSubmissionItem, OverdueDeliverablesAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_overdue_deliverable, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvDeliverableTitle: TextView = itemView.findViewById(R.id.tv_deliverable_title)
        private val tvProjectTeamName: TextView = itemView.findViewById(R.id.tv_project_team_name)
        private val tvOverdueGuide: TextView = itemView.findViewById(R.id.tv_overdue_guide)
        private val tvOverdueDeadline: TextView = itemView.findViewById(R.id.tv_overdue_deadline)

        fun bind(item: OverdueSubmissionItem) {
            tvDeliverableTitle.text = item.deliverableTitle
            tvProjectTeamName.text = "${item.projectTitle} • ${item.teamName}"
            tvOverdueGuide.text = "Guide: ${item.guideName ?: "Unassigned"}"
            tvOverdueDeadline.text = "Deadline: ${item.deadline}"

            itemView.setOnClickListener {
                onItemClick?.invoke(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<OverdueSubmissionItem>() {
        override fun areItemsTheSame(oldItem: OverdueSubmissionItem, newItem: OverdueSubmissionItem): Boolean {
            return oldItem.deliverableId == newItem.deliverableId && oldItem.teamId == newItem.teamId
        }

        override fun areContentsTheSame(oldItem: OverdueSubmissionItem, newItem: OverdueSubmissionItem): Boolean {
            return oldItem == newItem
        }
    }
}
