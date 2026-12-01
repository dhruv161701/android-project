package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ReportType

class ReportTypesAdapter(
    private var selectedType: ReportType,
    private val onTypeSelected: (ReportType) -> Unit
) : ListAdapter<ReportType, ReportTypesAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_report_type, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    fun setSelectedType(type: ReportType) {
        if (selectedType != type) {
            selectedType = type
            notifyDataSetChanged()
        }
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardReportType: MaterialCardView = itemView.findViewById(R.id.card_report_type)
        private val tvReportName: TextView = itemView.findViewById(R.id.tv_report_name)
        private val tvReportDescription: TextView = itemView.findViewById(R.id.tv_report_description)
        private val rbReportSelected: RadioButton = itemView.findViewById(R.id.rb_report_selected)

        fun bind(item: ReportType) {
            val context = itemView.context
            tvReportName.text = item.displayName
            tvReportDescription.text = item.description

            val isSelected = item == selectedType
            rbReportSelected.isChecked = isSelected

            if (isSelected) {
                cardReportType.strokeColor = ContextCompat.getColor(context, R.color.primary_warm_saffron)
                cardReportType.strokeWidth = 4
                cardReportType.setCardBackgroundColor(ContextCompat.getColor(context, R.color.role_selected_background))
            } else {
                cardReportType.strokeColor = ContextCompat.getColor(context, R.color.card_border)
                cardReportType.strokeWidth = 2
                cardReportType.setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_surface))
            }

            itemView.setOnClickListener {
                if (selectedType != item) {
                    selectedType = item
                    notifyDataSetChanged()
                    onTypeSelected(item)
                }
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ReportType>() {
        override fun areItemsTheSame(oldItem: ReportType, newItem: ReportType): Boolean {
            return oldItem == newItem
        }

        override fun areContentsTheSame(oldItem: ReportType, newItem: ReportType): Boolean {
            return oldItem == newItem
        }
    }
}
