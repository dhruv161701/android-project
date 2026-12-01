package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemSummaryStudentCardBinding
import com.marwadiuniversity.projam.model.EvaluationStatus
import com.marwadiuniversity.projam.model.StudentSummaryItem

class SummaryStudentsAdapter : ListAdapter<StudentSummaryItem, SummaryStudentsAdapter.SummaryViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SummaryViewHolder {
        val binding = ItemSummaryStudentCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SummaryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SummaryViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SummaryViewHolder(
        private val binding: ItemSummaryStudentCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: StudentSummaryItem) {
            val context = binding.root.context
            binding.tvSummaryStudentName.text = item.studentName
            binding.tvSummaryStudentEmail.text = item.studentEmail ?: ""

            when (item.evaluationStatus) {
                EvaluationStatus.SUBMITTED -> {
                    binding.tvSummaryStatusBadge.text = "SUBMITTED"
                    binding.tvSummaryStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_completed)
                    binding.tvSummaryStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.success))

                    val scoreStr = item.totalObtainedMarks?.let { "%.1f".format(it) } ?: "0.0"
                    val pctStr = "%.1f".format(item.percentage)
                    binding.tvSummaryMarks.text = "$scoreStr / ${item.maxPossibleMarks} ($pctStr%)"

                    val timeStr = item.submittedAt?.take(16)?.replace("T", " ") ?: "Finalized"
                    binding.tvSummaryTimestamp.visibility = View.VISIBLE
                    binding.tvSummaryTimestamp.text = "Submitted $timeStr"
                }
                EvaluationStatus.DRAFT -> {
                    binding.tvSummaryStatusBadge.text = "DRAFT"
                    binding.tvSummaryStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_pending)
                    binding.tvSummaryStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))

                    val scoreStr = item.totalObtainedMarks?.let { "%.1f".format(it) } ?: "0.0"
                    binding.tvSummaryMarks.text = "Draft: $scoreStr / ${item.maxPossibleMarks}"
                    binding.tvSummaryTimestamp.visibility = View.GONE
                }
                EvaluationStatus.NOT_STARTED -> {
                    binding.tvSummaryStatusBadge.text = "AWAITING"
                    binding.tvSummaryStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_draft)
                    binding.tvSummaryStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_text))

                    binding.tvSummaryMarks.text = "Not Evaluated (Max: ${item.maxPossibleMarks})"
                    binding.tvSummaryTimestamp.visibility = View.GONE
                }
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<StudentSummaryItem>() {
        override fun areItemsTheSame(oldItem: StudentSummaryItem, newItem: StudentSummaryItem): Boolean {
            return oldItem.studentId == newItem.studentId
        }

        override fun areContentsTheSame(oldItem: StudentSummaryItem, newItem: StudentSummaryItem): Boolean {
            return oldItem == newItem
        }
    }
}
