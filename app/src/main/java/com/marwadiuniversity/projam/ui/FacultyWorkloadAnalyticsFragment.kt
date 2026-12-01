package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.ChipGroup
import com.marwadiuniversity.projam.R
import kotlinx.coroutines.launch

class FacultyWorkloadAnalyticsFragment : Fragment() {

    private val viewModel: FacultyWorkloadAnalyticsViewModel by viewModels {
        FacultyWorkloadAnalyticsViewModel.Factory(
            context = requireContext(),
            departmentId = arguments?.getString(ARG_DEPT_ID),
            academicPeriodId = arguments?.getString(ARG_PERIOD_ID)
        )
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var btnRefresh: ImageButton
    private lateinit var spinnerDept: Spinner
    private lateinit var spinnerPeriod: Spinner

    private lateinit var tvWorkloadTotalFaculty: TextView
    private lateinit var tvWorkloadCapacityText: TextView
    private lateinit var tvWorkloadUtilizationPercent: TextView
    private lateinit var tvWorkloadMeetingsLogged: TextView

    private lateinit var etSearchFaculty: EditText
    private lateinit var chipGroupCapacity: ChipGroup
    private lateinit var rvFacultyWorkload: RecyclerView
    private lateinit var tvEmptyFaculty: TextView
    private lateinit var pbLoading: ProgressBar

    private lateinit var adapter: FacultyWorkloadAdapter
    private var isUpdatingSpinners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_faculty_workload_analytics, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        toolbar = view.findViewById(R.id.toolbar_faculty_workload)
        btnRefresh = view.findViewById(R.id.btn_refresh_workload)
        spinnerDept = view.findViewById(R.id.spinner_workload_dept)
        spinnerPeriod = view.findViewById(R.id.spinner_workload_period)

        tvWorkloadTotalFaculty = view.findViewById(R.id.tv_workload_total_faculty)
        tvWorkloadCapacityText = view.findViewById(R.id.tv_workload_capacity_text)
        tvWorkloadUtilizationPercent = view.findViewById(R.id.tv_workload_utilization_percent)
        tvWorkloadMeetingsLogged = view.findViewById(R.id.tv_workload_meetings_logged)

        etSearchFaculty = view.findViewById(R.id.et_search_faculty)
        chipGroupCapacity = view.findViewById(R.id.chip_group_capacity)
        rvFacultyWorkload = view.findViewById(R.id.rv_faculty_workload)
        tvEmptyFaculty = view.findViewById(R.id.tv_empty_faculty)
        pbLoading = view.findViewById(R.id.pb_workload_loading)

        adapter = FacultyWorkloadAdapter(onItemClick = {})
        rvFacultyWorkload.layoutManager = LinearLayoutManager(requireContext())
        rvFacultyWorkload.adapter = adapter
    }

    private fun setupListeners() {
        toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnRefresh.setOnClickListener {
            viewModel.refresh()
        }

        etSearchFaculty.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.setSearchQuery(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        chipGroupCapacity.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when {
                checkedIds.contains(R.id.chip_cap_available) -> "AVAILABLE"
                checkedIds.contains(R.id.chip_cap_at_capacity) -> "AT_CAPACITY"
                checkedIds.contains(R.id.chip_cap_over_capacity) -> "OVER_CAPACITY"
                else -> "ALL"
            }
            viewModel.setCapacityFilter(filter)
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is FacultyWorkloadAnalyticsUiState.Loading -> {
                            pbLoading.visibility = View.VISIBLE
                        }
                        is FacultyWorkloadAnalyticsUiState.Success -> {
                            pbLoading.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                            renderSuccessState(state)
                        }
                        is FacultyWorkloadAnalyticsUiState.Error -> {
                            pbLoading.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun renderSuccessState(state: FacultyWorkloadAnalyticsUiState.Success) {
        tvWorkloadTotalFaculty.text = state.totalFacultyCount.toString()
        tvWorkloadCapacityText.text = "${state.totalAssignedTeams} / ${state.totalMentorCapacity}"
        tvWorkloadUtilizationPercent.text = "${state.overallCapacityUtilizationPercentage}%"
        tvWorkloadMeetingsLogged.text = state.totalRecordedMeetings.toString()

        adapter.submitList(state.filteredFaculty)
        tvEmptyFaculty.visibility = if (state.filteredFaculty.isEmpty()) View.VISIBLE else View.GONE

        setupSpinners(state)
    }

    private fun setupSpinners(state: FacultyWorkloadAnalyticsUiState.Success) {
        if (isUpdatingSpinners) return
        isUpdatingSpinners = true

        val deptOptions = mutableListOf("All Departments")
        deptOptions.addAll(state.departments.map { it.name })
        val deptAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, deptOptions)
        spinnerDept.adapter = deptAdapter

        val selectedDeptIndex = if (state.selectedDepartmentId != null) {
            val idx = state.departments.indexOfFirst { it.id == state.selectedDepartmentId }
            if (idx >= 0) idx + 1 else 0
        } else 0
        spinnerDept.setSelection(selectedDeptIndex, false)

        spinnerDept.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!isUpdatingSpinners) {
                    val chosenId = if (position == 0) null else state.departments.getOrNull(position - 1)?.id
                    viewModel.selectDepartment(chosenId)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val periodOptions = mutableListOf("All Academic Periods")
        periodOptions.addAll(state.academicPeriods.map { it.name })
        val periodAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, periodOptions)
        spinnerPeriod.adapter = periodAdapter

        val selectedPeriodIndex = if (state.selectedAcademicPeriodId != null) {
            val idx = state.academicPeriods.indexOfFirst { it.id == state.selectedAcademicPeriodId }
            if (idx >= 0) idx + 1 else 0
        } else 0
        spinnerPeriod.setSelection(selectedPeriodIndex, false)

        spinnerPeriod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!isUpdatingSpinners) {
                    val chosenId = if (position == 0) null else state.academicPeriods.getOrNull(position - 1)?.id
                    viewModel.selectAcademicPeriod(chosenId)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        isUpdatingSpinners = false
    }

    companion object {
        private const val ARG_DEPT_ID = "arg_dept_id"
        private const val ARG_PERIOD_ID = "arg_period_id"

        fun newInstance(departmentId: String? = null, academicPeriodId: String? = null): FacultyWorkloadAnalyticsFragment {
            return FacultyWorkloadAnalyticsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_DEPT_ID, departmentId)
                    putString(ARG_PERIOD_ID, academicPeriodId)
                }
            }
        }
    }
}
