package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution

class HodGuideDistributionAdapter(
    private var items: List<HodFacultyGuideDistribution> = emptyList(),
    private val onItemClick: ((HodFacultyGuideDistribution) -> Unit)? = null
) : RecyclerView.Adapter<HodGuideDistributionAdapter.ViewHolder>() {

    fun updateList(newItems: List<HodFacultyGuideDistribution>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_hod_guide_distribution,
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
        private val tvStatusPill: TextView = itemView.findViewById(R.id.tv_capacity_status_pill)
        private val tvDesignationDept: TextView = itemView.findViewById(R.id.tv_faculty_designation_dept)
        private val tvAssignedVsMax: TextView = itemView.findViewById(R.id.tv_assigned_vs_max)
        private val tvAvailableSlots: TextView = itemView.findViewById(R.id.tv_available_slots)
        private val progressCapacity: LinearProgressIndicator = itemView.findViewById(R.id.progress_capacity)
        private val tvOverCapacityWarning: TextView = itemView.findViewById(R.id.tv_over_capacity_warning)

        fun bind(item: HodFacultyGuideDistribution) {
            tvName.text = item.facultyName
            tvDesignationDept.text = "${item.designation} • ${item.department}"
            tvAssignedVsMax.text = "Assigned: ${item.assignedTeamsCount} / ${item.maxTeamsCapacity} teams"

            val maxCap = maxOf(1, item.maxTeamsCapacity)
            val pct = (item.assignedTeamsCount * 100) / maxCap
            progressCapacity.progress = pct.coerceIn(0, 100)

            when {
                !item.isEligible -> {
                    tvStatusPill.text = "Inactive"
                    tvStatusPill.setTextColor(ContextCompat.getColor(itemView.context, android.R.color.darker_gray))
                    tvAvailableSlots.text = "Not accepting requests"
                    progressCapacity.setIndicatorColor(ContextCompat.getColor(itemView.context, android.R.color.darker_gray))
                    tvOverCapacityWarning.visibility = View.GONE
                }
                item.isOverCapacity -> {
                    tvStatusPill.text = "Over Limit"
                    tvStatusPill.setTextColor(0xFFB85C38.toInt())
                    tvAvailableSlots.text = "0 slots"
                    progressCapacity.setIndicatorColor(0xFFB85C38.toInt())
                    tvOverCapacityWarning.visibility = View.VISIBLE
                    tvOverCapacityWarning.text = "⚠️ Over Capacity: Faculty currently has ${item.assignedTeamsCount} teams (limit is ${item.maxTeamsCapacity})."
                }
                item.isAtCapacity -> {
                    tvStatusPill.text = "At Capacity"
                    tvStatusPill.setTextColor(0xFFC77720.toInt())
                    tvAvailableSlots.text = "0 slots left"
                    progressCapacity.setIndicatorColor(0xFFC77720.toInt())
                    tvOverCapacityWarning.visibility = View.GONE
                }
                else -> {
                    tvStatusPill.text = "Available (${item.availableCapacity} slots)"
                    tvStatusPill.setTextColor(0xFF3F5F45.toInt())
                    tvAvailableSlots.text = "${item.availableCapacity} slots remaining"
                    progressCapacity.setIndicatorColor(0xFF3F5F45.toInt())
                    tvOverCapacityWarning.visibility = View.GONE
                }
            }

            itemView.setOnClickListener {
                onItemClick?.invoke(item)
            }
        }
    }
}
