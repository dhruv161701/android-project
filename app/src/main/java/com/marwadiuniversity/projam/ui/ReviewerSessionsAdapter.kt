package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemReviewerSessionCardBinding
import com.marwadiuniversity.projam.model.ReviewerSession

class ReviewerSessionsAdapter(
    private val onSessionClick: (ReviewerSession) -> Unit
) : ListAdapter<ReviewerSession, ReviewerSessionsAdapter.SessionViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SessionViewHolder {
        val binding = ItemReviewerSessionCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SessionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SessionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SessionViewHolder(
        private val binding: ItemReviewerSessionCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ReviewerSession) {
            val context = binding.root.context
            binding.tvReviewName.text = "${item.reviewName} • Round ${item.reviewNumber}"
            binding.tvTeamName.text = item.teamName
            binding.tvProjectTitle.text = item.projectTitle ?: "Project Title Not Assigned"

            // Date and time slot
            val dateStr = item.scheduledDate ?: "Date TBD"
            val timeStr = if (!item.startTime.isNullOrBlank() && !item.endTime.isNullOrBlank()) {
                "${item.startTime.take(5)} - ${item.endTime.take(5)}"
            } else "Time TBD"
            binding.tvSessionDateTime.text = "$dateStr • $timeStr"
            binding.tvSessionLocation.text = item.location ?: "Venue TBD"

            val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val isToday = item.scheduledDate?.trim() == todayStr

            // Panel & Review Partner info: Show review partner ONLY if today date = review date
            if (isToday) {
                val partner = item.reviewPartnerName?.takeIf { it.isNotBlank() }
                if (partner != null) {
                    binding.tvPanelInfo.text = "${item.panelName} • Review Partner: $partner"
                } else {
                    binding.tvPanelInfo.text = "${item.panelName} • Today's Review Session"
                }
            } else {
                val fellowStr = if (item.fellowReviewersCount == 1) "1 fellow reviewer" else "${item.fellowReviewersCount} fellow reviewers"
                binding.tvPanelInfo.text = "${item.panelName} ($fellowStr)"
            }

            // Guide info
            binding.tvGuideName.text = if (item.isGuide) {
                "Project Guide: You (Observer)"
            } else {
                "Project Guide: ${item.guideName ?: "Unassigned"}"
            }

            // Status Badge & Action Button
            if (item.isGuide) {
                binding.tvEvalStatusBadge.text = "GUIDED TEAM • OBSERVER"
                binding.tvEvalStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_observer)
                binding.tvEvalStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning))
                binding.btnOpenSession.text = "Observe Session"
            } else if (!isToday && !item.isEvaluated) {
                binding.tvEvalStatusBadge.text = "Scheduled on $dateStr"
                binding.tvEvalStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_draft)
                binding.tvEvalStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_text))
                binding.btnOpenSession.text = "View Schedule"
            } else if (item.isEvaluated) {
                binding.tvEvalStatusBadge.text = "Completed (${item.submittedEvaluationsCount}/${item.totalStudentsCount})"
                binding.tvEvalStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_completed)
                binding.tvEvalStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.success))
                binding.btnOpenSession.text = "View Evaluations"
            } else if (item.submittedEvaluationsCount > 0 || item.draftEvaluationsCount > 0) {
                binding.tvEvalStatusBadge.text = "In Progress • ${item.submittedEvaluationsCount} / ${item.totalStudentsCount} Evaluated"
                binding.tvEvalStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_pending)
                binding.tvEvalStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                binding.btnOpenSession.text = "Mark Evaluation"
            } else {
                binding.tvEvalStatusBadge.text = "Remaining to Review (0 / ${item.totalStudentsCount})"
                binding.tvEvalStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_pending)
                binding.tvEvalStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                binding.btnOpenSession.text = "Mark Evaluation"
            }

            binding.btnOpenSession.setOnClickListener { onSessionClick(item) }
            binding.root.setOnClickListener { onSessionClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ReviewerSession>() {
        override fun areItemsTheSame(oldItem: ReviewerSession, newItem: ReviewerSession): Boolean {
            return oldItem.scheduleId == newItem.scheduleId
        }

        override fun areContentsTheSame(oldItem: ReviewerSession, newItem: ReviewerSession): Boolean {
            return oldItem == newItem
        }
    }
}
