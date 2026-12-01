package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.AcademicPeriod

class AcademicPeriodsAdapter(
    private var items: List<AcademicPeriod> = emptyList(),
    private val onEditClick: (AcademicPeriod) -> Unit,
    private val onSetActiveClick: (AcademicPeriod) -> Unit
) : RecyclerView.Adapter<AcademicPeriodsAdapter.ViewHolder>() {

    fun updateList(newItems: List<AcademicPeriod>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_academic_period_card,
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
        private val tvName: TextView = itemView.findViewById(R.id.tv_period_name)
        private val tvCodeDates: TextView = itemView.findViewById(R.id.tv_period_code_dates)
        private val tvActiveBadge: TextView = itemView.findViewById(R.id.tv_period_active_badge)
        private val tvTeamsCount: TextView = itemView.findViewById(R.id.tv_period_teams_count)
        private val tvProjectsCount: TextView = itemView.findViewById(R.id.tv_period_projects_count)
        private val btnEdit: ImageButton = itemView.findViewById(R.id.btn_edit_period)
        private val btnSetActive: MaterialButton = itemView.findViewById(R.id.btn_set_active)

        fun bind(period: AcademicPeriod) {
            tvName.text = period.name
            tvCodeDates.text = "${period.code} • ${period.dateRangeFormatted}"
            tvTeamsCount.text = "${period.teamsCount} Teams"
            tvProjectsCount.text = "${period.projectsCount} Projects"

            if (period.isActive) {
                tvActiveBadge.visibility = View.VISIBLE
                btnSetActive.visibility = View.GONE
            } else {
                tvActiveBadge.visibility = View.GONE
                btnSetActive.visibility = View.VISIBLE
            }

            btnEdit.setOnClickListener { onEditClick(period) }
            btnSetActive.setOnClickListener { onSetActiveClick(period) }
        }
    }
}
