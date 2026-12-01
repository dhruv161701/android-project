package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.SubmissionReview

class SubmissionReviewsAdapter :
    ListAdapter<SubmissionReview, SubmissionReviewsAdapter.ReviewViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReviewViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_submission_review, parent, false)
        return ReviewViewHolder(view)
    }

    override fun onBindViewHolder(holder: ReviewViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ReviewViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvBadge: TextView = itemView.findViewById(R.id.tv_review_action_badge)
        private val tvTime: TextView = itemView.findViewById(R.id.tv_review_time)
        private val tvReviewer: TextView = itemView.findViewById(R.id.tv_review_reviewer)
        private val tvFeedback: TextView = itemView.findViewById(R.id.tv_review_feedback)

        fun bind(item: SubmissionReview) {
            tvBadge.text = item.actionFormatted
            tvTime.text = item.createdAt

            val revName = item.reviewerName ?: "Faculty Reviewer"
            tvReviewer.text = "Reviewer: $revName"

            if (!item.feedback.isNullOrBlank()) {
                tvFeedback.visibility = View.VISIBLE
                tvFeedback.text = "Feedback: ${item.feedback}"
            } else {
                tvFeedback.visibility = View.GONE
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<SubmissionReview>() {
        override fun areItemsTheSame(oldItem: SubmissionReview, newItem: SubmissionReview): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: SubmissionReview, newItem: SubmissionReview): Boolean =
            oldItem == newItem
    }
}
