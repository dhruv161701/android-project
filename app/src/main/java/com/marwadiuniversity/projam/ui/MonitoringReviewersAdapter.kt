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
import com.marwadiuniversity.projam.model.ReviewerEvaluationProgress

class MonitoringReviewersAdapter : ListAdapter<ReviewerEvaluationProgress, MonitoringReviewersAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_monitoring_reviewer_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvReviewerName: TextView = itemView.findViewById(R.id.tv_reviewer_name)
        private val tvReviewerStatusBadge: TextView = itemView.findViewById(R.id.tv_reviewer_status_badge)
        private val tvReviewerEmail: TextView = itemView.findViewById(R.id.tv_reviewer_email)
        private val tvAssignedTeamsCount: TextView = itemView.findViewById(R.id.tv_assigned_teams_count)
        private val tvReviewerSubmitted: TextView = itemView.findViewById(R.id.tv_reviewer_submitted)
        private val tvReviewerDrafts: TextView = itemView.findViewById(R.id.tv_reviewer_drafts)
        private val tvReviewerPending: TextView = itemView.findViewById(R.id.tv_reviewer_pending)
        private val pbReviewerProgress: ProgressBar = itemView.findViewById(R.id.pb_reviewer_progress)

        fun bind(item: ReviewerEvaluationProgress) {
            val context = itemView.context
            tvReviewerName.text = item.facultyName
            tvReviewerEmail.text = item.facultyEmail ?: ""
            tvReviewerEmail.visibility = if (item.facultyEmail.isNullOrBlank()) View.GONE else View.VISIBLE

            tvAssignedTeamsCount.text = "Assigned Teams: ${item.assignedTeamsCount}"

            tvReviewerSubmitted.text = "Submitted: ${item.submittedEvaluations}"
            tvReviewerDrafts.text = "Drafts: ${item.draftEvaluations}"
            tvReviewerPending.text = "Pending: ${item.pendingEvaluations}"

            val pct = item.progressPercentage.toInt()
            pbReviewerProgress.progress = pct

            if (item.isComplete) {
                tvReviewerStatusBadge.text = "100% Done"
                tvReviewerStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_completed)
                tvReviewerStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                pbReviewerProgress.progressTintList = ContextCompat.getColorStateList(context, R.color.secondary_deep_olive)
            } else {
                tvReviewerStatusBadge.text = "$pct% Done"
                tvReviewerStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_in_progress)
                tvReviewerStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                pbReviewerProgress.progressTintList = ContextCompat.getColorStateList(context, R.color.primary_warm_saffron)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ReviewerEvaluationProgress>() {
        override fun areItemsTheSame(oldItem: ReviewerEvaluationProgress, newItem: ReviewerEvaluationProgress): Boolean {
            return oldItem.facultyId == newItem.facultyId
        }

        override fun areContentsTheSame(oldItem: ReviewerEvaluationProgress, newItem: ReviewerEvaluationProgress): Boolean {
            return oldItem == newItem
        }
    }
}
