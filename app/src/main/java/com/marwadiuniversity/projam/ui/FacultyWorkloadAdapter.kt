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
import com.marwadiuniversity.projam.model.FacultyWorkloadAnalytics

class FacultyWorkloadAdapter(
    private val onItemClick: ((FacultyWorkloadAnalytics) -> Unit)? = null
) : ListAdapter<FacultyWorkloadAnalytics, FacultyWorkloadAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_faculty_workload_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvFacultyName: TextView = itemView.findViewById(R.id.tv_faculty_name)
        private val tvFacultyDesignationDept: TextView = itemView.findViewById(R.id.tv_faculty_designation_dept)
        private val tvCapacityStatusBadge: TextView = itemView.findViewById(R.id.tv_capacity_status_badge)
        private val tvMentorshipLoadText: TextView = itemView.findViewById(R.id.tv_mentorship_load_text)
        private val pbCapacityGauge: ProgressBar = itemView.findViewById(R.id.pb_capacity_gauge)
        private val tvStatMeetings: TextView = itemView.findViewById(R.id.tv_stat_meetings)
        private val tvStatReviewPanels: TextView = itemView.findViewById(R.id.tv_stat_review_panels)
        private val tvStatPendingReviews: TextView = itemView.findViewById(R.id.tv_stat_pending_reviews)

        fun bind(item: FacultyWorkloadAnalytics) {
            val context = itemView.context
            tvFacultyName.text = item.facultyName
            tvFacultyDesignationDept.text = "${item.designation} • ${item.department}"

            // Capacity badge & gauge
            val assigned = item.assignedTeamsCount
            val max = item.maxTeamsCapacity
            val percent = item.capacityUtilizationPercentage

            tvCapacityStatusBadge.text = item.capacityStatusLabel.uppercase()
            when {
                assigned > max -> {
                    tvCapacityStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_rejected)
                    tvCapacityStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.error))
                    pbCapacityGauge.progressTintList = ContextCompat.getColorStateList(context, R.color.error)
                }
                assigned == max -> {
                    tvCapacityStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_completed)
                    tvCapacityStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                    pbCapacityGauge.progressTintList = ContextCompat.getColorStateList(context, R.color.secondary_deep_olive)
                }
                else -> {
                    tvCapacityStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_in_progress)
                    tvCapacityStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                    pbCapacityGauge.progressTintList = ContextCompat.getColorStateList(context, R.color.primary_warm_saffron)
                }
            }

            tvMentorshipLoadText.text = "$assigned / $max Teams ($percent%)"
            pbCapacityGauge.progress = percent

            // Stats
            tvStatMeetings.text = "${item.recordedMeetingsCount} Logged"
            tvStatReviewPanels.text = "${item.reviewResponsibilitiesCount} Panels"
            tvStatPendingReviews.text = "${item.pendingReviewEvaluationsCount} Pending"

            itemView.setOnClickListener {
                onItemClick?.invoke(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<FacultyWorkloadAnalytics>() {
        override fun areItemsTheSame(oldItem: FacultyWorkloadAnalytics, newItem: FacultyWorkloadAnalytics): Boolean {
            return oldItem.facultyId == newItem.facultyId
        }

        override fun areContentsTheSame(oldItem: FacultyWorkloadAnalytics, newItem: FacultyWorkloadAnalytics): Boolean {
            return oldItem == newItem
        }
    }
}
