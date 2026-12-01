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
import com.marwadiuniversity.projam.model.TeamEvaluationProgress

class MonitoringTeamsAdapter : ListAdapter<TeamEvaluationProgress, MonitoringTeamsAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_monitoring_team_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTeamName: TextView = itemView.findViewById(R.id.tv_team_name)
        private val tvTeamStatusBadge: TextView = itemView.findViewById(R.id.tv_team_status_badge)
        private val tvProjectTitle: TextView = itemView.findViewById(R.id.tv_project_title)
        private val tvPanelName: TextView = itemView.findViewById(R.id.tv_panel_name)
        private val tvAssignedReviewers: TextView = itemView.findViewById(R.id.tv_assigned_reviewers)
        private val tvEvalProgressLabel: TextView = itemView.findViewById(R.id.tv_eval_progress_label)
        private val tvEvalPendingLabel: TextView = itemView.findViewById(R.id.tv_eval_pending_label)

        fun bind(item: TeamEvaluationProgress) {
            val context = itemView.context
            tvTeamName.text = item.teamName

            val project = item.projectTitle ?: "Project"
            tvProjectTitle.text = "$project • ${item.studentCount} Members"

            tvPanelName.text = item.panelName

            if (item.assignedReviewers.isNotEmpty()) {
                tvAssignedReviewers.text = "Reviewers: ${item.assignedReviewers.joinToString(", ")}"
                tvAssignedReviewers.visibility = View.VISIBLE
            } else {
                tvAssignedReviewers.visibility = View.GONE
            }

            tvEvalProgressLabel.text = "Evaluations: ${item.submittedEvaluations} / ${item.expectedEvaluations} Submitted"
            tvEvalPendingLabel.text = "${item.pendingEvaluations} Pending"

            if (item.isComplete) {
                tvTeamStatusBadge.text = "Completed"
                tvTeamStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_completed)
                tvTeamStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                tvEvalPendingLabel.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
            } else {
                tvTeamStatusBadge.text = "In Progress"
                tvTeamStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_in_progress)
                tvTeamStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                tvEvalPendingLabel.setTextColor(ContextCompat.getColor(context, R.color.error))
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<TeamEvaluationProgress>() {
        override fun areItemsTheSame(oldItem: TeamEvaluationProgress, newItem: TeamEvaluationProgress): Boolean {
            return oldItem.teamId == newItem.teamId
        }

        override fun areContentsTheSame(oldItem: TeamEvaluationProgress, newItem: TeamEvaluationProgress): Boolean {
            return oldItem == newItem
        }
    }
}
