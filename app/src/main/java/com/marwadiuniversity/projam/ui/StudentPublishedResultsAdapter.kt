package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.StudentPublishedResultItem

class StudentPublishedResultsAdapter(
    private val onViewBreakdownClicked: (StudentPublishedResultItem) -> Unit
) : ListAdapter<StudentPublishedResultItem, StudentPublishedResultsAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student_published_result_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvPublishedReviewName: TextView = itemView.findViewById(R.id.tv_published_review_name)
        private val tvPublishedPeriodDept: TextView = itemView.findViewById(R.id.tv_published_period_dept)
        private val tvPublishedDate: TextView = itemView.findViewById(R.id.tv_published_date)
        private val tvStudentObtainedScore: TextView = itemView.findViewById(R.id.tv_student_obtained_score)
        private val tvStudentPercentage: TextView = itemView.findViewById(R.id.tv_student_percentage)
        private val btnViewBreakdown: MaterialButton = itemView.findViewById(R.id.btn_view_breakdown)

        fun bind(item: StudentPublishedResultItem) {
            val period = item.academicPeriodName ?: "Current Academic Period"
            val dept = item.departmentName ?: "Department"

            if (!item.studentName.isNullOrBlank()) {
                tvPublishedReviewName.text = "${item.reviewName} • ${item.studentName}"
                tvPublishedPeriodDept.text = "${item.studentName} • $period • $dept"
            } else {
                tvPublishedReviewName.text = item.reviewName
                tvPublishedPeriodDept.text = "$period • $dept"
            }

            val pubDate = item.publishedAt ?: "Recently Published"
            tvPublishedDate.text = "Published on: $pubDate"

            tvStudentObtainedScore.text = String.format("%.1f / %.0f", item.totalObtainedMarks, item.maxPossibleMarks)
            tvStudentPercentage.text = String.format("%.1f%% Final Marks", item.percentage)

            btnViewBreakdown.setOnClickListener { onViewBreakdownClicked(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<StudentPublishedResultItem>() {
        override fun areItemsTheSame(oldItem: StudentPublishedResultItem, newItem: StudentPublishedResultItem): Boolean {
            return oldItem.resultId == newItem.resultId
        }

        override fun areContentsTheSame(oldItem: StudentPublishedResultItem, newItem: StudentPublishedResultItem): Boolean {
            return oldItem == newItem
        }
    }
}
