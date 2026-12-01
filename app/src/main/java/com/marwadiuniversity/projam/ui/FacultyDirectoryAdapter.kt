package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution

class FacultyDirectoryAdapter(
    private var items: List<HodFacultyGuideDistribution> = emptyList(),
    private val onConfigureCapacityClick: (HodFacultyGuideDistribution) -> Unit
) : RecyclerView.Adapter<FacultyDirectoryAdapter.ViewHolder>() {

    fun updateList(newItems: List<HodFacultyGuideDistribution>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_faculty_directory_card,
            parent,
            false
        )
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tv_faculty_name)
        private val tvDesignationDept: TextView = itemView.findViewById(R.id.tv_faculty_designation_dept)
        private val tvEmail: TextView = itemView.findViewById(R.id.tv_faculty_email)
        private val tvEligibility: TextView = itemView.findViewById(R.id.tv_eligibility_badge)
        private val tvCapacityMetric: TextView = itemView.findViewById(R.id.tv_capacity_metric)
        private val tvAvailableMetric: TextView = itemView.findViewById(R.id.tv_available_metric)
        private val progressCapacity: LinearProgressIndicator = itemView.findViewById(R.id.progress_capacity)
        private val tvOverCapacityBanner: TextView = itemView.findViewById(R.id.tv_over_capacity_banner)
        private val btnConfigure: MaterialButton = itemView.findViewById(R.id.btn_configure_capacity)

        fun bind(faculty: HodFacultyGuideDistribution) {
            tvName.text = faculty.facultyName
            tvDesignationDept.text = "${faculty.designation} • ${faculty.department}"
            tvEmail.text = "ID: ${faculty.facultyId}"
            tvCapacityMetric.text = "Assigned: ${faculty.assignedTeamsCount} / ${faculty.maxTeamsCapacity} teams"

            val maxCap = maxOf(1, faculty.maxTeamsCapacity)
            val pct = (faculty.assignedTeamsCount * 100) / maxCap
            progressCapacity.progress = pct.coerceIn(0, 100)

            if (faculty.isEligible) {
                tvEligibility.text = "Eligible"
                tvEligibility.setTextColor(0xFF3F5F45.toInt())
            } else {
                tvEligibility.text = "Inactive"
                tvEligibility.setTextColor(ContextCompat.getColor(itemView.context, android.R.color.darker_gray))
            }

            if (faculty.isOverCapacity) {
                tvAvailableMetric.text = "0 slots (Over limit)"
                tvAvailableMetric.setTextColor(0xFFB85C38.toInt())
                progressCapacity.setIndicatorColor(0xFFB85C38.toInt())
                tvOverCapacityBanner.visibility = View.VISIBLE
                tvOverCapacityBanner.text = "⚠️ Over Capacity: Faculty currently guides ${faculty.assignedTeamsCount} teams (limit is ${faculty.maxTeamsCapacity})."
            } else if (faculty.isAtCapacity) {
                tvAvailableMetric.text = "0 slots (At capacity)"
                tvAvailableMetric.setTextColor(0xFFC77720.toInt())
                progressCapacity.setIndicatorColor(0xFFC77720.toInt())
                tvOverCapacityBanner.visibility = View.GONE
            } else {
                tvAvailableMetric.text = "${faculty.availableCapacity} slots available"
                tvAvailableMetric.setTextColor(0xFF3F5F45.toInt())
                progressCapacity.setIndicatorColor(0xFF3F5F45.toInt())
                tvOverCapacityBanner.visibility = View.GONE
            }

            btnConfigure.setOnClickListener {
                onConfigureCapacityClick(faculty)
            }
        }
    }
}
