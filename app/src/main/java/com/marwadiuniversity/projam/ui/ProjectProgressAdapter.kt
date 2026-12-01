package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ProjectProgressAnalytics

class ProjectProgressAdapter(
    private val onItemClick: ((ProjectProgressAnalytics) -> Unit)? = null
) : ListAdapter<ProjectProgressAnalytics, ProjectProgressAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_project_progress_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvProjectTitle: TextView = itemView.findViewById(R.id.tv_project_title)
        private val tvProjectStatusBadge: TextView = itemView.findViewById(R.id.tv_project_status_badge)
        private val tvTeamAndGuide: TextView = itemView.findViewById(R.id.tv_team_and_guide)
        private val layoutWarningBadges: View = itemView.findViewById(R.id.layout_warning_badges)
        private val tvStalledBadge: TextView = itemView.findViewById(R.id.tv_stalled_badge)
        private val tvOverdueTasksBadge: TextView = itemView.findViewById(R.id.tv_overdue_tasks_badge)
        private val tvTasksProgressPercent: TextView = itemView.findViewById(R.id.tv_tasks_progress_percent)
        private val pbProjectProgress: ProgressBar = itemView.findViewById(R.id.pb_project_progress)
        private val tvDeliverableStatus: TextView = itemView.findViewById(R.id.tv_deliverable_status)
        private val tvLastActivity: TextView = itemView.findViewById(R.id.tv_last_activity)

        fun bind(item: ProjectProgressAnalytics) {
            val context = itemView.context
            tvProjectTitle.text = item.projectTitle

            val guide = item.guideName ?: "No Guide Assigned"
            tvTeamAndGuide.text = "${item.teamName} • Guide: $guide"

            // Status badge
            val isCompleted = item.status.equals("completed", ignoreCase = true)
            tvProjectStatusBadge.text = item.status.replace("_", " ").uppercase()
            if (isCompleted) {
                tvProjectStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_completed)
                tvProjectStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
            } else {
                tvProjectStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_in_progress)
                tvProjectStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
            }

            // Warning badges
            val hasWarnings = item.isStalled || item.hasOverdueTasks
            layoutWarningBadges.visibility = if (hasWarnings) View.VISIBLE else View.GONE
            tvStalledBadge.visibility = if (item.isStalled) View.VISIBLE else View.GONE
            tvOverdueTasksBadge.visibility = if (item.hasOverdueTasks) View.VISIBLE else View.GONE

            // Task Progress
            val percent = item.taskCompletionPercentage
            tvTasksProgressPercent.text = "$percent% (${item.completedTasksCount}/${item.totalTasksCount})"
            pbProjectProgress.progress = percent

            // Deliverable status & activity
            val deliv = item.deliverableStatus.replace("_", " ").replaceFirstChar { it.uppercase() }
            tvDeliverableStatus.text = "Deliverables: $deliv"
            tvLastActivity.text = if (item.lastActivityDate.isNotBlank()) "Active: ${item.lastActivityDate}" else ""

            itemView.setOnClickListener {
                onItemClick?.invoke(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ProjectProgressAnalytics>() {
        override fun areItemsTheSame(oldItem: ProjectProgressAnalytics, newItem: ProjectProgressAnalytics): Boolean {
            return oldItem.projectId == newItem.projectId
        }

        override fun areContentsTheSame(oldItem: ProjectProgressAnalytics, newItem: ProjectProgressAnalytics): Boolean {
            return oldItem == newItem
        }
    }
}
