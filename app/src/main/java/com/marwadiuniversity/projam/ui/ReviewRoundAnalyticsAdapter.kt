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
import com.marwadiuniversity.projam.model.ReviewRoundAnalyticsItem

class ReviewRoundAnalyticsAdapter(
    private val onItemClick: ((ReviewRoundAnalyticsItem) -> Unit)? = null
) : ListAdapter<ReviewRoundAnalyticsItem, ReviewRoundAnalyticsAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_review_round_analytics, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvRoundTitle: TextView = itemView.findViewById(R.id.tv_round_title)
        private val tvRoundStatusBadge: TextView = itemView.findViewById(R.id.tv_round_status_badge)
        private val tvEvalProgressPercent: TextView = itemView.findViewById(R.id.tv_eval_progress_percent)
        private val pbRoundEvalProgress: ProgressBar = itemView.findViewById(R.id.pb_round_eval_progress)
        private val tvRoundScheduledTeams: TextView = itemView.findViewById(R.id.tv_round_scheduled_teams)
        private val tvRoundPendingEvals: TextView = itemView.findViewById(R.id.tv_round_pending_evals)
        private val tvRoundAvgScore: TextView = itemView.findViewById(R.id.tv_round_avg_score)

        fun bind(item: ReviewRoundAnalyticsItem) {
            val context = itemView.context
            tvRoundTitle.text = item.roundTitle

            // Status badge
            val isCompleted = item.status.equals("completed", ignoreCase = true)
            tvRoundStatusBadge.text = item.status.replace("_", " ").uppercase()
            if (isCompleted) {
                tvRoundStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_completed)
                tvRoundStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
            } else {
                tvRoundStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_in_progress)
                tvRoundStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
            }

            // Progress
            val percent = item.completionPercentage
            val total = item.completedEvaluationsCount + item.pendingEvaluationsCount
            tvEvalProgressPercent.text = "$percent% (${item.completedEvaluationsCount}/$total)"
            pbRoundEvalProgress.progress = percent

            // Stats
            tvRoundScheduledTeams.text = "${item.scheduledTeamsCount} Teams"
            tvRoundPendingEvals.text = "${item.pendingEvaluationsCount} Pending"
            tvRoundAvgScore.text = if (item.averageScore != null) String.format("%.1f / 100", item.averageScore) else "N/A"

            itemView.setOnClickListener {
                onItemClick?.invoke(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ReviewRoundAnalyticsItem>() {
        override fun areItemsTheSame(oldItem: ReviewRoundAnalyticsItem, newItem: ReviewRoundAnalyticsItem): Boolean {
            return oldItem.roundId == newItem.roundId
        }

        override fun areContentsTheSame(oldItem: ReviewRoundAnalyticsItem, newItem: ReviewRoundAnalyticsItem): Boolean {
            return oldItem == newItem
        }
    }
}
