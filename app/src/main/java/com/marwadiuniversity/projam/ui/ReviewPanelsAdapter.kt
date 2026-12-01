package com.marwadiuniversity.projam.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.PanelFacultyMember
import com.marwadiuniversity.projam.model.ReviewPanel

class ReviewPanelsAdapter(
    private var panels: List<ReviewPanel> = emptyList(),
    private var isEditable: Boolean = true,
    private val onAddReviewer: (ReviewPanel) -> Unit,
    private val onEditPanel: (ReviewPanel) -> Unit,
    private val onDeletePanel: (ReviewPanel) -> Unit,
    private val onRemoveFaculty: (ReviewPanel, PanelFacultyMember) -> Unit
) : RecyclerView.Adapter<ReviewPanelsAdapter.PanelViewHolder>() {

    fun updateList(newPanels: List<ReviewPanel>, editable: Boolean = isEditable) {
        panels = newPanels
        isEditable = editable
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PanelViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_review_panel, parent, false)
        return PanelViewHolder(view)
    }

    override fun onBindViewHolder(holder: PanelViewHolder, position: Int) {
        holder.bind(panels[position])
    }

    override fun getItemCount(): Int = panels.size

    inner class PanelViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvPanelName: TextView = itemView.findViewById(R.id.tv_panel_name)
        private val tvPanelTeamsCountPill: TextView = itemView.findViewById(R.id.tv_panel_teams_count_pill)
        private val tvPanelDescription: TextView = itemView.findViewById(R.id.tv_panel_description)
        private val btnAssignFaculty: MaterialButton = itemView.findViewById(R.id.btn_assign_faculty)
        private val layoutFacultyContainer: LinearLayout = itemView.findViewById(R.id.layout_faculty_container)
        private val tvEmptyPanelFaculty: TextView = itemView.findViewById(R.id.tv_empty_panel_faculty)
        private val layoutPanelActions: LinearLayout = itemView.findViewById(R.id.layout_panel_actions)
        private val btnEditPanel: MaterialButton = itemView.findViewById(R.id.btn_edit_panel)
        private val btnDeletePanel: MaterialButton = itemView.findViewById(R.id.btn_delete_panel)

        fun bind(panel: ReviewPanel) {
            tvPanelName.text = panel.name
            val teamsCount = panel.assignedTeamsCount
            tvPanelTeamsCountPill.text = "$teamsCount Team${if (teamsCount == 1) "" else "s"} Assigned"

            if (!panel.description.isNullOrBlank()) {
                tvPanelDescription.visibility = View.VISIBLE
                tvPanelDescription.text = panel.description
            } else {
                tvPanelDescription.visibility = View.GONE
            }

            // Populate faculty members list
            layoutFacultyContainer.removeAllViews()
            if (panel.facultyMembers.isEmpty()) {
                tvEmptyPanelFaculty.visibility = View.VISIBLE
            } else {
                tvEmptyPanelFaculty.visibility = View.GONE
                val inflater = LayoutInflater.from(itemView.context)
                panel.facultyMembers.forEach { member ->
                    val rowView = inflater.inflate(android.R.layout.simple_list_item_2, layoutFacultyContainer, false)
                    val text1 = rowView.findViewById<TextView>(android.R.id.text1)
                    val text2 = rowView.findViewById<TextView>(android.R.id.text2)

                    val roleBadge = if (member.isChair) " [Committee Chair]" else " [Reviewer]"
                    text1.text = "${member.facultyName}$roleBadge"
                    text1.textSize = 13f
                    text1.setTextColor(if (member.isChair) Color.parseColor("#C77720") else Color.parseColor("#171717"))

                    text2.text = "${member.designation ?: "Faculty"} • ${member.department ?: "Engineering"}"
                    text2.textSize = 11f
                    text2.setTextColor(Color.parseColor("#6B665D"))

                    // Add long click to remove if editable
                    if (isEditable) {
                        rowView.setOnLongClickListener {
                            onRemoveFaculty(panel, member)
                            true
                        }
                    }

                    layoutFacultyContainer.addView(rowView)
                }
            }

            if (isEditable) {
                btnAssignFaculty.visibility = View.VISIBLE
                layoutPanelActions.visibility = View.VISIBLE
                btnAssignFaculty.setOnClickListener { onAddReviewer(panel) }
                btnEditPanel.setOnClickListener { onEditPanel(panel) }
                btnDeletePanel.setOnClickListener { onDeletePanel(panel) }
            } else {
                btnAssignFaculty.visibility = View.GONE
                layoutPanelActions.visibility = View.GONE
            }
        }
    }
}
