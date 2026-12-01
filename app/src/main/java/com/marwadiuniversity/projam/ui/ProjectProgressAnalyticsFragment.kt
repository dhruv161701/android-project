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
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.marwadiuniversity.projam.R
import kotlinx.coroutines.launch

class ProjectProgressAnalyticsFragment : Fragment() {

    private val viewModel: ProjectProgressAnalyticsViewModel by viewModels {
        ProjectProgressAnalyticsViewModel.Factory(
            context = requireContext(),
            departmentId = arguments?.getString(ARG_DEPT_ID),
            academicPeriodId = arguments?.getString(ARG_PERIOD_ID)
        )
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var btnRefresh: ImageButton
    private lateinit var spinnerDept: Spinner
    private lateinit var spinnerPeriod: Spinner

    private lateinit var tvStripTotalProjects: TextView
    private lateinit var tvStripAvgProgress: TextView
    private lateinit var tvStripStalled: TextView
    private lateinit var tvStripOverdueTasks: TextView

    private lateinit var etSearchProjects: EditText
    private lateinit var chipGroupStatus: ChipGroup
    private lateinit var chipFilterStalled: Chip
    private lateinit var chipFilterOverdue: Chip
    private lateinit var rvProjectProgress: RecyclerView
    private lateinit var tvEmptyProjects: TextView
    private lateinit var pbLoading: ProgressBar

    private lateinit var adapter: ProjectProgressAdapter
    private var isUpdatingSpinners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_project_progress_analytics, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        toolbar = view.findViewById(R.id.toolbar_project_progress)
        btnRefresh = view.findViewById(R.id.btn_refresh_project_progress)
        spinnerDept = view.findViewById(R.id.spinner_progress_dept)
        spinnerPeriod = view.findViewById(R.id.spinner_progress_period)

        tvStripTotalProjects = view.findViewById(R.id.tv_strip_total_projects)
        tvStripAvgProgress = view.findViewById(R.id.tv_strip_avg_progress)
        tvStripStalled = view.findViewById(R.id.tv_strip_stalled)
        tvStripOverdueTasks = view.findViewById(R.id.tv_strip_overdue_tasks)

        etSearchProjects = view.findViewById(R.id.et_search_projects)
        chipGroupStatus = view.findViewById(R.id.chip_group_status)
        chipFilterStalled = view.findViewById(R.id.chip_filter_stalled)
        chipFilterOverdue = view.findViewById(R.id.chip_filter_overdue)
        rvProjectProgress = view.findViewById(R.id.rv_project_progress)
        tvEmptyProjects = view.findViewById(R.id.tv_empty_projects)
        pbLoading = view.findViewById(R.id.pb_progress_loading)

        adapter = ProjectProgressAdapter(onItemClick = {})
        rvProjectProgress.layoutManager = LinearLayoutManager(requireContext())
        rvProjectProgress.adapter = adapter
    }

    private fun setupListeners() {
        toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnRefresh.setOnClickListener {
            viewModel.refresh()
        }

        etSearchProjects.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.setSearchQuery(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            val status = when {
                checkedIds.contains(R.id.chip_status_in_progress) -> "in_progress"
                checkedIds.contains(R.id.chip_status_completed) -> "completed"
                else -> "ALL"
            }
            viewModel.setStatusFilter(status)
        }

        chipFilterStalled.setOnCheckedChangeListener { _, isChecked ->
            viewModel.toggleStalledOnly(isChecked)
        }

        chipFilterOverdue.setOnCheckedChangeListener { _, isChecked ->
            viewModel.toggleOverdueOnly(isChecked)
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is ProjectProgressAnalyticsUiState.Loading -> {
                            pbLoading.visibility = View.VISIBLE
                        }
                        is ProjectProgressAnalyticsUiState.Success -> {
                            pbLoading.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                            renderSuccessState(state)
                        }
                        is ProjectProgressAnalyticsUiState.Error -> {
                            pbLoading.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun renderSuccessState(state: ProjectProgressAnalyticsUiState.Success) {
        tvStripTotalProjects.text = state.totalProjectsCount.toString()
        tvStripAvgProgress.text = "${state.averageTaskCompletionPercentage}%"
        tvStripStalled.text = state.stalledProjectsCount.toString()
        tvStripOverdueTasks.text = state.overdueTasksCount.toString()

        adapter.submitList(state.filteredProjects)
        tvEmptyProjects.visibility = if (state.filteredProjects.isEmpty()) View.VISIBLE else View.GONE

        setupSpinners(state)
    }

    private fun setupSpinners(state: ProjectProgressAnalyticsUiState.Success) {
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

        fun newInstance(departmentId: String? = null, academicPeriodId: String? = null): ProjectProgressAnalyticsFragment {
            return ProjectProgressAnalyticsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_DEPT_ID, departmentId)
                    putString(ARG_PERIOD_ID, academicPeriodId)
                }
            }
        }
    }
}
