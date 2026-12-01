package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemSessionStudentCardBinding
import com.marwadiuniversity.projam.model.EvaluationStatus
import com.marwadiuniversity.projam.model.SessionStudentItem

class SessionStudentsAdapter(
    private var isGuide: Boolean = false,
    private val onStudentClick: (SessionStudentItem) -> Unit
) : ListAdapter<SessionStudentItem, SessionStudentsAdapter.StudentViewHolder>(DiffCallback) {

    fun setGuideMode(isGuide: Boolean) {
        if (this.isGuide != isGuide) {
            this.isGuide = isGuide
            notifyDataSetChanged()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StudentViewHolder {
        val binding = ItemSessionStudentCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return StudentViewHolder(binding)
    }

    override fun onBindViewHolder(holder: StudentViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class StudentViewHolder(
        private val binding: ItemSessionStudentCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: SessionStudentItem) {
            val context = binding.root.context
            val initial = item.studentName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
            binding.tvStudentInitial.text = initial
            binding.tvStudentName.text = item.studentName
            binding.tvStudentEmail.text = item.studentEmail ?: ""

            binding.ivLeaderStar.visibility = if (item.isLeader) View.VISIBLE else View.GONE

            if (isGuide) {
                binding.tvStudentStatusBadge.text = "Observer • Evaluation Exempt"
                binding.tvStudentStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_observer)
                binding.tvStudentStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning))
                binding.btnEvaluateStudent.text = "View Details"
            } else {
                when (item.status) {
                    EvaluationStatus.SUBMITTED -> {
                        binding.tvStudentStatusBadge.text = "Submitted: ${item.totalObtainedMarks} / ${item.maxPossibleMarks}"
                        binding.tvStudentStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_completed)
                        binding.tvStudentStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.success))
                        binding.btnEvaluateStudent.text = "View Marks"
                    }
                    EvaluationStatus.DRAFT -> {
                        binding.tvStudentStatusBadge.text = "Draft: ${item.totalObtainedMarks} / ${item.maxPossibleMarks}"
                        binding.tvStudentStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_pending)
                        binding.tvStudentStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                        binding.btnEvaluateStudent.text = "Continue Draft"
                    }
                    EvaluationStatus.NOT_STARTED -> {
                        binding.tvStudentStatusBadge.text = "Not Evaluated (0 / ${item.maxPossibleMarks})"
                        binding.tvStudentStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_status_badge_draft)
                        binding.tvStudentStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_text))
                        binding.btnEvaluateStudent.text = "Evaluate"
                    }
                }
            }

            binding.btnEvaluateStudent.setOnClickListener { onStudentClick(item) }
            binding.root.setOnClickListener { onStudentClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<SessionStudentItem>() {
        override fun areItemsTheSame(oldItem: SessionStudentItem, newItem: SessionStudentItem): Boolean {
            return oldItem.studentId == newItem.studentId
        }

        override fun areContentsTheSame(oldItem: SessionStudentItem, newItem: SessionStudentItem): Boolean {
            return oldItem == newItem
        }
    }
}
