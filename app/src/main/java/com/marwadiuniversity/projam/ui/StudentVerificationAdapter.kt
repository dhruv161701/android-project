package com.marwadiuniversity.projam.ui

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
import com.marwadiuniversity.projam.model.StudentVerificationItem

class StudentVerificationAdapter(
    private val onInspectClicked: (StudentVerificationItem) -> Unit
) : ListAdapter<StudentVerificationItem, StudentVerificationAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student_verification_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvStudentName: TextView = itemView.findViewById(R.id.tv_student_name)
        private val tvVerificationStatusBadge: TextView = itemView.findViewById(R.id.tv_verification_status_badge)
        private val tvStudentTeamProject: TextView = itemView.findViewById(R.id.tv_student_team_project)
        private val layoutDiscrepancyAlert: LinearLayout = itemView.findViewById(R.id.layout_discrepancy_alert)
        private val tvDiscrepancyMsg: TextView = itemView.findViewById(R.id.tv_discrepancy_msg)
        private val tvCalculatedAverageScore: TextView = itemView.findViewById(R.id.tv_calculated_average_score)
        private val tvPercentageLabel: TextView = itemView.findViewById(R.id.tv_percentage_label)
        private val tvReviewersCountLabel: TextView = itemView.findViewById(R.id.tv_reviewers_count_label)
        private val tvScoreSpreadLabel: TextView = itemView.findViewById(R.id.tv_score_spread_label)
        private val btnInspectBreakdown: MaterialButton = itemView.findViewById(R.id.btn_inspect_breakdown)

        fun bind(item: StudentVerificationItem) {
            val context = itemView.context
            val nameText = if (item.isLeader) "${item.studentName} ★ (Leader)" else item.studentName
            tvStudentName.text = nameText

            val project = item.projectTitle ?: "Project"
            tvStudentTeamProject.text = "${item.teamName} • $project"

            val avg = item.calculatedAverageScore ?: 0.0
            tvCalculatedAverageScore.text = String.format("%.1f / %.0f", avg, item.maxPossibleMarks)
            tvPercentageLabel.text = String.format("%.1f%% Average Score", item.percentage)

            tvReviewersCountLabel.text = "${item.submittedEvaluationsCount} / ${item.expectedReviewersCount} Reviewers"
            tvScoreSpreadLabel.text = String.format("Spread: %.1f pts", item.scoreSpread)

            // Discrepancy Alert
            if (item.hasScoreDiscrepancy) {
                layoutDiscrepancyAlert.visibility = View.VISIBLE
                tvDiscrepancyMsg.text = String.format("Score Discrepancy: %.1f pts spread between reviewers (>15 pts).", item.scoreSpread)
                tvVerificationStatusBadge.text = "Discrepancy"
                tvVerificationStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_discrepancy)
                tvVerificationStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.error))
            } else {
                layoutDiscrepancyAlert.visibility = View.GONE
                if (item.isComplete) {
                    tvVerificationStatusBadge.text = "Verified"
                    tvVerificationStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_completed)
                    tvVerificationStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                } else {
                    tvVerificationStatusBadge.text = "In Progress"
                    tvVerificationStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_in_progress)
                    tvVerificationStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                }
            }

            btnInspectBreakdown.setOnClickListener { onInspectClicked(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<StudentVerificationItem>() {
        override fun areItemsTheSame(oldItem: StudentVerificationItem, newItem: StudentVerificationItem): Boolean {
            return oldItem.studentId == newItem.studentId
        }

        override fun areContentsTheSame(oldItem: StudentVerificationItem, newItem: StudentVerificationItem): Boolean {
            return oldItem == newItem
        }
    }
}
