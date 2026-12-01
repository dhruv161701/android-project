package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ReviewTeamSchedule

class ReviewTeamSchedulesAdapter(
    private var schedules: List<ReviewTeamSchedule> = emptyList(),
    private var isEditable: Boolean = true,
    private val onEditSlot: (ReviewTeamSchedule) -> Unit,
    private val onRemoveTeam: (ReviewTeamSchedule) -> Unit
) : RecyclerView.Adapter<ReviewTeamSchedulesAdapter.ScheduleViewHolder>() {

    fun updateList(newSchedules: List<ReviewTeamSchedule>, editable: Boolean = isEditable) {
        schedules = newSchedules
        isEditable = editable
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ScheduleViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_review_team_schedule, parent, false)
        return ScheduleViewHolder(view)
    }

    override fun onBindViewHolder(holder: ScheduleViewHolder, position: Int) {
        holder.bind(schedules[position])
    }

    override fun getItemCount(): Int = schedules.size

    inner class ScheduleViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvSchedTeamName: TextView = itemView.findViewById(R.id.tv_sched_team_name)
        private val tvSchedPanelPill: TextView = itemView.findViewById(R.id.tv_sched_panel_pill)
        private val tvSchedProjectTitle: TextView = itemView.findViewById(R.id.tv_sched_project_title)
        private val tvSchedLeader: TextView = itemView.findViewById(R.id.tv_sched_leader)
        private val tvSchedGuide: TextView = itemView.findViewById(R.id.tv_sched_guide)
        private val tvSchedSlot: TextView = itemView.findViewById(R.id.tv_sched_slot)
        private val tvSchedLocation: TextView = itemView.findViewById(R.id.tv_sched_location)
        private val layoutSchedActions: LinearLayout = itemView.findViewById(R.id.layout_sched_actions)
        private val btnEditSchedule: MaterialButton = itemView.findViewById(R.id.btn_edit_schedule)
        private val btnRemoveTeam: MaterialButton = itemView.findViewById(R.id.btn_remove_team)

        fun bind(schedule: ReviewTeamSchedule) {
            tvSchedTeamName.text = schedule.teamName
            tvSchedProjectTitle.text = "Project: ${schedule.projectTitle ?: "N/A"}"
            tvSchedLeader.text = "Leader: ${schedule.leaderName ?: "N/A"}"
            tvSchedGuide.text = "Guide: ${schedule.guideName ?: "Unassigned"}"

            if (!schedule.panelName.isNullOrBlank()) {
                tvSchedPanelPill.visibility = View.VISIBLE
                tvSchedPanelPill.text = schedule.panelName
            } else {
                tvSchedPanelPill.visibility = View.VISIBLE
                tvSchedPanelPill.text = "No Panel Assigned"
            }

            tvSchedSlot.text = "${schedule.scheduledDate} • ${schedule.formattedTimeSlot}"
            tvSchedLocation.text = schedule.location

            if (isEditable) {
                layoutSchedActions.visibility = View.VISIBLE
                btnEditSchedule.setOnClickListener { onEditSlot(schedule) }
                btnRemoveTeam.setOnClickListener { onRemoveTeam(schedule) }
            } else {
                layoutSchedActions.visibility = View.GONE
            }
        }
    }
}
