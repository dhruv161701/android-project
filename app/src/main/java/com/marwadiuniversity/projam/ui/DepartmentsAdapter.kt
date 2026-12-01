package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.Department

class DepartmentsAdapter(
    private var items: List<Department> = emptyList(),
    private val onEditClick: (Department) -> Unit,
    private val onToggleStatusClick: (Department) -> Unit
) : RecyclerView.Adapter<DepartmentsAdapter.ViewHolder>() {

    fun updateList(newItems: List<Department>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_department_card,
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
        private val tvCode: TextView = itemView.findViewById(R.id.tv_department_code)
        private val tvName: TextView = itemView.findViewById(R.id.tv_department_name)
        private val tvDesc: TextView = itemView.findViewById(R.id.tv_department_desc)
        private val tvStatusPill: TextView = itemView.findViewById(R.id.tv_department_status_pill)
        private val tvStudentCount: TextView = itemView.findViewById(R.id.tv_student_count_badge)
        private val tvFacultyCount: TextView = itemView.findViewById(R.id.tv_faculty_count_badge)
        private val btnEdit: ImageButton = itemView.findViewById(R.id.btn_edit_department)
        private val btnToggle: MaterialButton = itemView.findViewById(R.id.btn_toggle_status)

        fun bind(department: Department) {
            tvCode.text = department.code
            tvName.text = department.name
            tvDesc.text = department.description ?: "No description provided."
            tvStudentCount.text = "${department.studentCount} Students"
            tvFacultyCount.text = "${department.facultyCount} Faculty"

            if (department.isActive) {
                tvStatusPill.text = "Active"
                tvStatusPill.setTextColor(0xFF3F5F45.toInt())
                btnToggle.text = "Deactivate"
                btnToggle.setTextColor(0xFFB85C38.toInt())
            } else {
                tvStatusPill.text = "Inactive"
                tvStatusPill.setTextColor(ContextCompat.getColor(itemView.context, android.R.color.darker_gray))
                btnToggle.text = "Activate"
                btnToggle.setTextColor(0xFF3F5F45.toInt())
            }

            btnEdit.setOnClickListener { onEditClick(department) }
            btnToggle.setOnClickListener { onToggleStatusClick(department) }
        }
    }
}
