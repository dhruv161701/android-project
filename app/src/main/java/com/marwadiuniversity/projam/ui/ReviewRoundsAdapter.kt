package com.marwadiuniversity.projam.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ReviewRound
import com.marwadiuniversity.projam.model.ReviewRoundStatus

class ReviewRoundsAdapter(
    private var rounds: List<ReviewRound> = emptyList(),
    private val onOpenDetails: (ReviewRound) -> Unit,
    private val onEdit: (ReviewRound) -> Unit,
    private val onCancel: (ReviewRound) -> Unit
) : RecyclerView.Adapter<ReviewRoundsAdapter.ReviewRoundViewHolder>() {

    fun updateList(newRounds: List<ReviewRound>) {
        rounds = newRounds
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReviewRoundViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_review_round_card, parent, false)
        return ReviewRoundViewHolder(view)
    }

    override fun onBindViewHolder(holder: ReviewRoundViewHolder, position: Int) {
        holder.bind(rounds[position])
    }

    override fun getItemCount(): Int = rounds.size

    inner class ReviewRoundViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvRoundSequence: TextView = itemView.findViewById(R.id.tv_round_sequence)
        private val tvRoundStatusPill: TextView = itemView.findViewById(R.id.tv_round_status_pill)
        private val tvRoundName: TextView = itemView.findViewById(R.id.tv_round_name)
        private val tvRoundDeptPeriod: TextView = itemView.findViewById(R.id.tv_round_dept_period)
        private val tvRoundDates: TextView = itemView.findViewById(R.id.tv_round_dates)
        private val tvRoundTeamsCount: TextView = itemView.findViewById(R.id.tv_round_teams_count)
        private val tvRoundFacultyCount: TextView = itemView.findViewById(R.id.tv_round_faculty_count)
        private val tvRoundCriteriaCount: TextView = itemView.findViewById(R.id.tv_round_criteria_count)
        private val tvRoundTotalMarks: TextView = itemView.findViewById(R.id.tv_round_total_marks)
        private val btnCancelRound: MaterialButton = itemView.findViewById(R.id.btn_cancel_round)
        private val btnEditRound: MaterialButton = itemView.findViewById(R.id.btn_edit_round)
        private val btnOpenRoundDetails: MaterialButton = itemView.findViewById(R.id.btn_open_round_details)

        fun bind(round: ReviewRound) {
            tvRoundSequence.text = "Round #${round.reviewNumber}"
            tvRoundName.text = round.name
            tvRoundDeptPeriod.text = "${round.departmentName} • ${round.academicPeriodName}"
            tvRoundDates.text = round.formattedDateRange

            tvRoundTeamsCount.text = round.assignedTeamsCount.toString()
            tvRoundFacultyCount.text = round.assignedFacultyCount.toString()
            tvRoundCriteriaCount.text = round.totalCriteriaCount.toString()
            tvRoundTotalMarks.text = "${round.totalMaxMarks.toInt()} M"

            // Status Badge Coloring
            when (round.reviewStatus) {
                ReviewRoundStatus.DRAFT -> {
                    tvRoundStatusPill.text = "Draft"
                    tvRoundStatusPill.setTextColor(Color.parseColor("#B85C38"))
                    tvRoundStatusPill.setBackgroundColor(Color.parseColor("#FCEFE7"))
                    btnCancelRound.visibility = View.VISIBLE
                    btnEditRound.visibility = View.VISIBLE
                }
                ReviewRoundStatus.PUBLISHED -> {
                    tvRoundStatusPill.text = "Published"
                    tvRoundStatusPill.setTextColor(Color.parseColor("#C77720"))
                    tvRoundStatusPill.setBackgroundColor(Color.parseColor("#FDF3E7"))
                    btnCancelRound.visibility = View.VISIBLE
                    btnEditRound.visibility = View.GONE
                }
                ReviewRoundStatus.IN_PROGRESS -> {
                    tvRoundStatusPill.text = "In Progress"
                    tvRoundStatusPill.setTextColor(Color.parseColor("#3F5F45"))
                    tvRoundStatusPill.setBackgroundColor(Color.parseColor("#E8F0E9"))
                    btnCancelRound.visibility = View.GONE
                    btnEditRound.visibility = View.GONE
                }
                ReviewRoundStatus.COMPLETED -> {
                    tvRoundStatusPill.text = "Completed"
                    tvRoundStatusPill.setTextColor(Color.parseColor("#171717"))
                    tvRoundStatusPill.setBackgroundColor(Color.parseColor("#EFEAE0"))
                    btnCancelRound.visibility = View.GONE
                    btnEditRound.visibility = View.GONE
                }
                ReviewRoundStatus.CANCELLED -> {
                    tvRoundStatusPill.text = "Cancelled"
                    tvRoundStatusPill.setTextColor(Color.parseColor("#888888"))
                    tvRoundStatusPill.setBackgroundColor(Color.parseColor("#EEEEEE"))
                    btnCancelRound.visibility = View.GONE
                    btnEditRound.visibility = View.GONE
                }
            }

            btnOpenRoundDetails.setOnClickListener {
                onOpenDetails(round)
            }

            btnEditRound.setOnClickListener {
                onEdit(round)
            }

            btnCancelRound.setOnClickListener {
                onCancel(round)
            }
        }
    }
}
