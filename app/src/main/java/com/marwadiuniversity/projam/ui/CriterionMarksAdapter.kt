package com.marwadiuniversity.projam.ui

import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.databinding.ItemCriterionMarkInputBinding
import com.marwadiuniversity.projam.model.CriterionMarkItem

class CriterionMarksAdapter(
    private var isReadOnly: Boolean = false,
    private val onMarkChanged: (criterionId: String, text: String) -> Unit
) : RecyclerView.Adapter<CriterionMarksAdapter.CriterionViewHolder>() {

    private val items = mutableListOf<CriterionMarkItem>()

    fun submitList(newItems: List<CriterionMarkItem>, readOnly: Boolean = isReadOnly) {
        this.isReadOnly = readOnly
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CriterionViewHolder {
        val binding = ItemCriterionMarkInputBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return CriterionViewHolder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: CriterionViewHolder, position: Int) {
        holder.bind(items[position])
    }

    inner class CriterionViewHolder(
        private val binding: ItemCriterionMarkInputBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var textWatcher: TextWatcher? = null

        fun bind(item: CriterionMarkItem) {
            binding.tvCriterionName.text = item.criterionName
            binding.tvCriterionMaxBadge.text = "Max: ${item.maxMarks}"
            binding.tvMaxSuffix.text = "/ ${item.maxMarks}"

            if (!item.criterionDescription.isNullOrBlank()) {
                binding.tvCriterionDescription.visibility = View.VISIBLE
                binding.tvCriterionDescription.text = item.criterionDescription
            } else {
                binding.tvCriterionDescription.visibility = View.GONE
            }

            // Remove previous watcher before setting text
            textWatcher?.let { binding.etMarks.removeTextChangedListener(it) }

            val markText = item.marksObtained?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            } ?: ""

            if (binding.etMarks.text.toString() != markText) {
                binding.etMarks.setText(markText)
            }

            binding.etMarks.isEnabled = !isReadOnly
            binding.tilMarks.isEnabled = !isReadOnly

            // Inline error display
            if (!item.validationError.isNullOrBlank()) {
                binding.tvCriterionError.visibility = View.VISIBLE
                binding.tvCriterionError.text = item.validationError
            } else {
                binding.tvCriterionError.visibility = View.GONE
            }

            textWatcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    onMarkChanged(item.criterionId, s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            }
            binding.etMarks.addTextChangedListener(textWatcher)
        }
    }
}
