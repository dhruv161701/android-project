package com.marwadiuniversity.projam.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.DeliverableSubmissionStatus
import com.marwadiuniversity.projam.model.ProjectDeliverable

class TeamDeliverablesAdapter(
    private val isTeamLeader: Boolean,
    private val onHistoryClick: (ProjectDeliverable) -> Unit,
    private val onSubmitClick: (ProjectDeliverable) -> Unit
) : ListAdapter<ProjectDeliverable, TeamDeliverablesAdapter.DeliverableViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DeliverableViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_team_deliverable, parent, false)
        return DeliverableViewHolder(view)
    }

    override fun onBindViewHolder(holder: DeliverableViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class DeliverableViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_deliverable_title)
        private val tvStatusBadge: TextView = itemView.findViewById(R.id.tv_deliverable_status_badge)
        private val tvDesc: TextView = itemView.findViewById(R.id.tv_deliverable_desc)
        private val tvDueDate: TextView = itemView.findViewById(R.id.tv_deliverable_due_date)
        private val tvFormats: TextView = itemView.findViewById(R.id.tv_deliverable_formats)
        private val layoutFeedback: LinearLayout = itemView.findViewById(R.id.layout_feedback_preview)
        private val tvFeedbackContent: TextView = itemView.findViewById(R.id.tv_feedback_content)
        private val btnHistory: MaterialButton = itemView.findViewById(R.id.btn_deliverable_history)
        private val btnSubmit: MaterialButton = itemView.findViewById(R.id.btn_deliverable_submit)

        fun bind(deliverable: ProjectDeliverable) {
            tvTitle.text = deliverable.title
            tvDesc.text = deliverable.description ?: deliverable.submissionInstructions ?: ""
            tvDueDate.text = "Due: ${deliverable.dueDate}"

            val formatsStr = deliverable.allowedFormats.joinToString(", ") { it.uppercase() }
            tvFormats.text = "$formatsStr • Max ${deliverable.maxFileSizeMb} MB"

            val status = deliverable.currentSubmissionStatus
            tvStatusBadge.text = status.displayName

            when (status) {
                DeliverableSubmissionStatus.DRAFT,
                DeliverableSubmissionStatus.NOT_SUBMITTED -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_badge)
                    tvStatusBadge.setTextColor(ContextCompat.getColor(itemView.context, R.color.muted_text))
                }
                DeliverableSubmissionStatus.SUBMITTED -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_submitted)
                    tvStatusBadge.setTextColor(Color.parseColor("#0288D1"))
                }
                DeliverableSubmissionStatus.UNDER_REVIEW -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_under_review)
                    tvStatusBadge.setTextColor(Color.parseColor("#E65100"))
                }
                DeliverableSubmissionStatus.ACCEPTED -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_accepted)
                    tvStatusBadge.setTextColor(Color.parseColor("#2E7D32"))
                }
                DeliverableSubmissionStatus.REJECTED -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_rejected)
                    tvStatusBadge.setTextColor(Color.parseColor("#C62828"))
                }
                DeliverableSubmissionStatus.REVISION_REQUESTED -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_revision)
                    tvStatusBadge.setTextColor(Color.parseColor("#D84315"))
                }
                DeliverableSubmissionStatus.LATE -> {
                    tvStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_late)
                    tvStatusBadge.setTextColor(Color.parseColor("#D84315"))
                }
            }

            val feedback = deliverable.submission?.currentReviewFeedback
            if (!feedback.isNullOrBlank() && (status == DeliverableSubmissionStatus.REVISION_REQUESTED || status == DeliverableSubmissionStatus.REJECTED)) {
                layoutFeedback.visibility = View.VISIBLE
                tvFeedbackContent.text = feedback
            } else {
                layoutFeedback.visibility = View.GONE
            }

            // Only team leader can submit / resubmit
            if (isTeamLeader) {
                btnSubmit.visibility = View.VISIBLE
                if (status == DeliverableSubmissionStatus.ACCEPTED) {
                    btnSubmit.isEnabled = false
                    btnSubmit.text = "Accepted"
                } else if (status == DeliverableSubmissionStatus.NOT_SUBMITTED) {
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Submit"
                } else {
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Resubmit"
                }
            } else {
                btnSubmit.visibility = View.GONE
            }

            btnHistory.setOnClickListener { onHistoryClick(deliverable) }
            btnSubmit.setOnClickListener { onSubmitClick(deliverable) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ProjectDeliverable>() {
        override fun areItemsTheSame(oldItem: ProjectDeliverable, newItem: ProjectDeliverable): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ProjectDeliverable, newItem: ProjectDeliverable): Boolean =
            oldItem == newItem
    }
}
