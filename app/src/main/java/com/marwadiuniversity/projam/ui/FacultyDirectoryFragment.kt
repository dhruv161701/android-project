package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import kotlinx.coroutines.launch

class FacultyDirectoryFragment : Fragment() {

    private val viewModel: FacultyDirectoryViewModel by viewModels {
        FacultyDirectoryViewModel.Factory(requireContext())
    }

    private lateinit var btnBack: ImageButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var progressLoading: ProgressBar
    private lateinit var etSearchFaculty: EditText
    private lateinit var chipGroupDepartment: ChipGroup
    private lateinit var tvNotificationBanner: TextView
    private lateinit var rvFacultyDirectory: RecyclerView
    private lateinit var tvEmptyFaculty: TextView

    private lateinit var adapter: FacultyDirectoryAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_faculty_directory, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        btnBack = view.findViewById(R.id.btn_back)
        btnRefresh = view.findViewById(R.id.btn_refresh_faculty)
        progressLoading = view.findViewById(R.id.progress_loading)
        etSearchFaculty = view.findViewById(R.id.et_search_faculty)
        chipGroupDepartment = view.findViewById(R.id.chip_group_department)
        tvNotificationBanner = view.findViewById(R.id.tv_notification_banner)
        rvFacultyDirectory = view.findViewById(R.id.rv_faculty_directory)
        tvEmptyFaculty = view.findViewById(R.id.tv_empty_faculty)

        adapter = FacultyDirectoryAdapter(
            onConfigureCapacityClick = { faculty ->
                viewModel.openCapacityDialog(faculty)
                showCapacityDialog(faculty)
            }
        )
        rvFacultyDirectory.layoutManager = LinearLayoutManager(requireContext())
        rvFacultyDirectory.adapter = adapter
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnRefresh.setOnClickListener {
            viewModel.loadFaculty()
        }

        etSearchFaculty.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                viewModel.searchFaculty(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        chipGroupDepartment.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val selectedDept = when (checkedIds.first()) {
                R.id.chip_dept_ce -> "Computer Engineering"
                R.id.chip_dept_it -> "Information Technology"
                R.id.chip_dept_civil -> "Civil Engineering"
                R.id.chip_dept_mech -> "Mechanical Engineering"
                R.id.chip_dept_elect -> "Electrical Engineering"
                R.id.chip_dept_ai -> "Chemical Engineering"
                else -> "All"
            }
            viewModel.filterByDepartment(selectedDept)
        }
    }

    private fun showCapacityDialog(faculty: HodFacultyGuideDistribution) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_configure_faculty_capacity, null)
        val tvFacultyName = dialogView.findViewById<TextView>(R.id.tv_dialog_faculty_name)
        val tvAssignedInfo = dialogView.findViewById<TextView>(R.id.tv_dialog_assigned_info)
        val etMaxTeams = dialogView.findViewById<EditText>(R.id.et_max_teams)
        val switchEligible = dialogView.findViewById<MaterialSwitch>(R.id.switch_is_eligible)
        val etDesignation = dialogView.findViewById<EditText>(R.id.et_faculty_designation)
        val etDepartment = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.et_faculty_department)
        val tvOverCapacityWarning = dialogView.findViewById<TextView>(R.id.tv_dialog_over_capacity_warning)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_dialog_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_save)

        tvFacultyName.text = "Configure: ${faculty.facultyName}"
        tvAssignedInfo.text = "Currently assigned to ${faculty.assignedTeamsCount} active project teams."
        etMaxTeams.setText(faculty.maxTeamsCapacity.toString())
        switchEligible.isChecked = faculty.isEligible
        etDesignation.setText(faculty.designation)

        val deptAdapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            CompleteProfileFragment.STANDARD_DEPARTMENTS
        )
        etDepartment.setAdapter(deptAdapter)
        etDepartment.setText(faculty.department.ifBlank { "Civil Engineering" }, false)

        etMaxTeams.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                val inputNum = s?.toString()?.toIntOrNull() ?: 0
                if (inputNum < faculty.assignedTeamsCount) {
                    tvOverCapacityWarning.visibility = View.VISIBLE
                } else {
                    tvOverCapacityWarning.visibility = View.GONE
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val maxTeams = etMaxTeams.text?.toString()?.toIntOrNull() ?: 0
            val isEligible = switchEligible.isChecked
            val designation = etDesignation.text?.toString().orEmpty().trim()
            val department = etDepartment.text?.toString().orEmpty().trim()

            if (maxTeams < 1) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Maximum teams quota must be at least 1."
                return@setOnClickListener
            }

            viewModel.updateGuideCapacity(
                maxTeams = maxTeams,
                isEligible = isEligible,
                designation = designation.ifBlank { null },
                department = department.ifBlank { null }
            )
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    adapter.updateList(state.filteredFaculty)

                    if (state.filteredFaculty.isEmpty() && !state.isLoading) {
                        tvEmptyFaculty.visibility = View.VISIBLE
                    } else {
                        tvEmptyFaculty.visibility = View.GONE
                    }

                    when {
                        !state.actionSuccessMessage.isNullOrBlank() -> {
                            tvNotificationBanner.visibility = View.VISIBLE
                            tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_success)
                            tvNotificationBanner.setTextColor(0xFF3F5F45.toInt())
                            tvNotificationBanner.text = state.actionSuccessMessage
                        }
                        !state.errorMessage.isNullOrBlank() -> {
                            tvNotificationBanner.visibility = View.VISIBLE
                            tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_error)
                            tvNotificationBanner.setTextColor(0xFFB85C38.toInt())
                            tvNotificationBanner.text = state.errorMessage
                        }
                        else -> {
                            tvNotificationBanner.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun newInstance(): FacultyDirectoryFragment = FacultyDirectoryFragment()
    }
}
