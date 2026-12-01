package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.EvaluationCriterion

class EvaluationCriteriaAdapter(
    private var criteria: List<EvaluationCriterion> = emptyList(),
    private var isEditable: Boolean = true,
    private val onEdit: (EvaluationCriterion) -> Unit,
    private val onDelete: (EvaluationCriterion) -> Unit
) : RecyclerView.Adapter<EvaluationCriteriaAdapter.CriterionViewHolder>() {

    fun updateList(newCriteria: List<EvaluationCriterion>, editable: Boolean = isEditable) {
        criteria = newCriteria
        isEditable = editable
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CriterionViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_evaluation_criterion, parent, false)
        return CriterionViewHolder(view)
    }

    override fun onBindViewHolder(holder: CriterionViewHolder, position: Int) {
        holder.bind(criteria[position], position + 1)
    }

    override fun getItemCount(): Int = criteria.size

    inner class CriterionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvCriterionOrder: TextView = itemView.findViewById(R.id.tv_criterion_order)
        private val tvCriterionName: TextView = itemView.findViewById(R.id.tv_criterion_name)
        private val tvCriterionDescription: TextView = itemView.findViewById(R.id.tv_criterion_description)
        private val tvCriterionMaxMarks: TextView = itemView.findViewById(R.id.tv_criterion_max_marks)
        private val layoutCriterionActions: LinearLayout = itemView.findViewById(R.id.layout_criterion_actions)
        private val btnEditCriterion: ImageButton = itemView.findViewById(R.id.btn_edit_criterion)
        private val btnDeleteCriterion: ImageButton = itemView.findViewById(R.id.btn_delete_criterion)

        fun bind(criterion: EvaluationCriterion, displayIndex: Int) {
            tvCriterionOrder.text = displayIndex.toString()
            tvCriterionName.text = criterion.name
            if (!criterion.description.isNullOrBlank()) {
                tvCriterionDescription.visibility = View.VISIBLE
                tvCriterionDescription.text = criterion.description
            } else {
                tvCriterionDescription.visibility = View.GONE
            }

            val marksText = if (criterion.maxMarks % 1.0 == 0.0) {
                "${criterion.maxMarks.toInt()} M"
            } else {
                "${criterion.maxMarks} M"
            }
            tvCriterionMaxMarks.text = marksText

            if (isEditable) {
                layoutCriterionActions.visibility = View.VISIBLE
                btnEditCriterion.setOnClickListener { onEdit(criterion) }
                btnDeleteCriterion.setOnClickListener { onDelete(criterion) }
            } else {
                layoutCriterionActions.visibility = View.GONE
            }
        }
    }
}
