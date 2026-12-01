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
import com.marwadiuniversity.projam.model.DeliverableSubmissionStatus
import com.marwadiuniversity.projam.model.ProjectSubmission

class GuideSubmissionsAdapter(
    private val onReviewClick: (ProjectSubmission) -> Unit
) : ListAdapter<ProjectSubmission, GuideSubmissionsAdapter.SubmissionViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SubmissionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_guide_submission, parent, false)
        return SubmissionViewHolder(view)
    }

    override fun onBindViewHolder(holder: SubmissionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SubmissionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTeamName: TextView = itemView.findViewById(R.id.tv_guide_team_name)
        private val tvStatusBadge: TextView = itemView.findViewById(R.id.tv_guide_submission_status_badge)
        private val tvDeliverableTitle: TextView = itemView.findViewById(R.id.tv_guide_deliverable_title)
        private val tvFileInfo: TextView = itemView.findViewById(R.id.tv_guide_file_info)
        private val tvSubmitterInfo: TextView = itemView.findViewById(R.id.tv_guide_submitter_info)
        private val tvLateIndicator: TextView = itemView.findViewById(R.id.tv_guide_late_indicator)
        private val btnReview: MaterialButton = itemView.findViewById(R.id.btn_guide_review_submission)

        fun bind(submission: ProjectSubmission) {
            val team = submission.teamName ?: "Team"
            val project = if (!submission.projectTitle.isNullOrBlank()) " • ${submission.projectTitle}" else ""
            tvTeamName.text = "$team$project"

            tvDeliverableTitle.text = submission.deliverableTitle

            val sizeStr = formatFileSize(submission.fileSizeBytes)
            tvFileInfo.text = "${submission.fileName} (v${submission.versionNumber}) • $sizeStr"

            val submitter = submission.submitterName ?: "Team Member"
            tvSubmitterInfo.text = "Submitted by $submitter • ${submission.submittedAt}"

            tvLateIndicator.visibility = if (submission.isLate) View.VISIBLE else View.GONE

            val status = submission.statusEnum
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

            btnReview.setOnClickListener { onReviewClick(submission) }
        }

        private fun formatFileSize(bytes: Long): String {
            if (bytes <= 0) return "0 B"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format("%.2f MB", mb)
                kb >= 1.0 -> String.format("%.1f KB", kb)
                else -> "$bytes B"
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ProjectSubmission>() {
        override fun areItemsTheSame(oldItem: ProjectSubmission, newItem: ProjectSubmission): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ProjectSubmission, newItem: ProjectSubmission): Boolean =
            oldItem == newItem
    }
}
