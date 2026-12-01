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
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.HodResultRoundItem
import com.marwadiuniversity.projam.model.ResultStatus

class HodResultRoundsAdapter(
    private val onMonitorClicked: (HodResultRoundItem) -> Unit,
    private val onVerifyClicked: (HodResultRoundItem) -> Unit,
    private val onFinalizeClicked: (HodResultRoundItem) -> Unit,
    private val onPublishClicked: (HodResultRoundItem) -> Unit
) : ListAdapter<HodResultRoundItem, HodResultRoundsAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_hod_result_round_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvRoundName: TextView = itemView.findViewById(R.id.tv_round_name)
        private val tvRoundStatusBadge: TextView = itemView.findViewById(R.id.tv_round_status_badge)
        private val tvRoundDeptPeriod: TextView = itemView.findViewById(R.id.tv_round_dept_period)
        private val tvAssignedTeams: TextView = itemView.findViewById(R.id.tv_assigned_teams)
        private val tvAssignedStudents: TextView = itemView.findViewById(R.id.tv_assigned_students)
        private val tvEvaluationsCount: TextView = itemView.findViewById(R.id.tv_evaluations_count)
        private val tvCompletionPercentage: TextView = itemView.findViewById(R.id.tv_completion_percentage)
        private val pbRoundProgress: ProgressBar = itemView.findViewById(R.id.pb_round_progress)
        private val tvFinalizedPublishedTime: TextView = itemView.findViewById(R.id.tv_finalized_published_time)
        private val btnMonitorProgress: MaterialButton = itemView.findViewById(R.id.btn_monitor_progress)
        private val btnVerifyResults: MaterialButton = itemView.findViewById(R.id.btn_verify_results)
        private val btnFinalizeResults: MaterialButton = itemView.findViewById(R.id.btn_finalize_results)
        private val btnPublishResults: MaterialButton = itemView.findViewById(R.id.btn_publish_results)

        fun bind(item: HodResultRoundItem) {
            val context = itemView.context
            tvRoundName.text = item.name

            val dept = item.departmentName ?: "Department"
            val period = item.academicPeriodName ?: "Academic Period"
            tvRoundDeptPeriod.text = "$dept • $period"

            tvAssignedTeams.text = "${item.totalAssignedTeams} Teams"
            tvAssignedStudents.text = "${item.totalAssignedStudents} Students"

            tvEvaluationsCount.text = "${item.submittedEvaluations} / ${item.expectedEvaluations} Evaluated"
            val pct = item.completionPercentage
            tvCompletionPercentage.text = "$pct% Complete"
            pbRoundProgress.progress = pct

            // Configure status badge
            when (item.statusEnum) {
                ResultStatus.PUBLISHED -> {
                    tvRoundStatusBadge.text = "Published"
                    tvRoundStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_published)
                    tvRoundStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                    btnFinalizeResults.visibility = View.GONE
                    btnPublishResults.visibility = View.GONE
                }
                ResultStatus.FINALIZED -> {
                    tvRoundStatusBadge.text = "Finalized"
                    tvRoundStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_finalized)
                    tvRoundStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                    btnFinalizeResults.visibility = View.GONE
                    btnPublishResults.visibility = View.VISIBLE
                    btnPublishResults.isEnabled = true
                }
                ResultStatus.READY_FOR_VERIFICATION -> {
                    tvRoundStatusBadge.text = "Ready for Verification"
                    tvRoundStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_verified)
                    tvRoundStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                    btnFinalizeResults.visibility = View.VISIBLE
                    btnFinalizeResults.isEnabled = true
                    btnPublishResults.visibility = View.GONE
                }
                ResultStatus.IN_PROGRESS -> {
                    tvRoundStatusBadge.text = "In Progress"
                    tvRoundStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_in_progress)
                    tvRoundStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                    btnFinalizeResults.visibility = View.VISIBLE
                    btnFinalizeResults.isEnabled = item.isReadyForVerification
                    btnPublishResults.visibility = View.GONE
                }
                ResultStatus.PENDING -> {
                    tvRoundStatusBadge.text = "Pending"
                    tvRoundStatusBadge.setBackgroundResource(R.drawable.bg_status_badge_pending)
                    tvRoundStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_text))
                    btnFinalizeResults.visibility = View.GONE
                    btnPublishResults.visibility = View.GONE
                }
            }

            // Timestamps
            if (!item.resultsPublishedAt.isNullOrBlank()) {
                tvFinalizedPublishedTime.visibility = View.VISIBLE
                tvFinalizedPublishedTime.text = "Published: ${item.resultsPublishedAt}"
            } else if (!item.resultsFinalizedAt.isNullOrBlank()) {
                tvFinalizedPublishedTime.visibility = View.VISIBLE
                tvFinalizedPublishedTime.text = "Finalized: ${item.resultsFinalizedAt}"
            } else {
                tvFinalizedPublishedTime.visibility = View.GONE
            }

            btnMonitorProgress.setOnClickListener { onMonitorClicked(item) }
            btnVerifyResults.setOnClickListener { onVerifyClicked(item) }
            btnFinalizeResults.setOnClickListener { onFinalizeClicked(item) }
            btnPublishResults.setOnClickListener { onPublishClicked(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<HodResultRoundItem>() {
        override fun areItemsTheSame(oldItem: HodResultRoundItem, newItem: HodResultRoundItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: HodResultRoundItem, newItem: HodResultRoundItem): Boolean {
            return oldItem == newItem
        }
    }
}
