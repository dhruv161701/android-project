package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.appbar.MaterialToolbar
import com.marwadiuniversity.projam.R
import kotlinx.coroutines.launch

class HodAnalyticsOverviewFragment : Fragment() {

    private val viewModel: HodAnalyticsOverviewViewModel by viewModels {
        HodAnalyticsOverviewViewModel.Factory(
            context = requireContext(),
            departmentId = arguments?.getString(ARG_DEPT_ID),
            academicPeriodId = arguments?.getString(ARG_PERIOD_ID)
        )
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var btnRefresh: ImageButton
    private lateinit var spinnerDepartment: Spinner
    private lateinit var spinnerAcademicPeriod: Spinner
    private lateinit var tvOverviewDeptName: TextView
    private lateinit var tvOverviewPeriodName: TextView

    private lateinit var tvKpiTotalStudents: TextView
    private lateinit var tvKpiTotalFaculty: TextView
    private lateinit var tvKpiActiveTeams: TextView
    private lateinit var tvKpiActiveProjects: TextView
    private lateinit var tvKpiWithGuide: TextView
    private lateinit var tvKpiWithoutGuide: TextView
    private lateinit var tvKpiPendingGuideReq: TextView
    private lateinit var tvKpiPendingEvals: TextView
    private lateinit var tvKpiPublishedResults: TextView
    private lateinit var tvKpiOverdueSubmissions: TextView

    private lateinit var cardNavProjectProgress: View
    private lateinit var cardNavFacultyWorkload: View
    private lateinit var cardNavReviewAnalytics: View
    private lateinit var cardNavDeliverablesAnalytics: View
    private lateinit var cardNavAuditLogs: View
    private lateinit var cardNavReportsExport: View
    private lateinit var pbLoading: ProgressBar

    private var isUpdatingSpinners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_hod_analytics_overview, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        toolbar = view.findViewById(R.id.toolbar_analytics)
        btnRefresh = view.findViewById(R.id.btn_refresh_analytics)
        spinnerDepartment = view.findViewById(R.id.spinner_department)
        spinnerAcademicPeriod = view.findViewById(R.id.spinner_academic_period)
        tvOverviewDeptName = view.findViewById(R.id.tv_overview_dept_name)
        tvOverviewPeriodName = view.findViewById(R.id.tv_overview_period_name)

        tvKpiTotalStudents = view.findViewById(R.id.tv_kpi_total_students)
        tvKpiTotalFaculty = view.findViewById(R.id.tv_kpi_total_faculty)
        tvKpiActiveTeams = view.findViewById(R.id.tv_kpi_active_teams)
        tvKpiActiveProjects = view.findViewById(R.id.tv_kpi_active_projects)
        tvKpiWithGuide = view.findViewById(R.id.tv_kpi_with_guide)
        tvKpiWithoutGuide = view.findViewById(R.id.tv_kpi_without_guide)
        tvKpiPendingGuideReq = view.findViewById(R.id.tv_kpi_pending_guide_req)
        tvKpiPendingEvals = view.findViewById(R.id.tv_kpi_pending_evals)
        tvKpiPublishedResults = view.findViewById(R.id.tv_kpi_published_results)
        tvKpiOverdueSubmissions = view.findViewById(R.id.tv_kpi_overdue_submissions)

        cardNavProjectProgress = view.findViewById(R.id.card_nav_project_progress)
        cardNavFacultyWorkload = view.findViewById(R.id.card_nav_faculty_workload)
        cardNavReviewAnalytics = view.findViewById(R.id.card_nav_review_analytics)
        cardNavDeliverablesAnalytics = view.findViewById(R.id.card_nav_deliverables_analytics)
        cardNavAuditLogs = view.findViewById(R.id.card_nav_audit_logs)
        cardNavReportsExport = view.findViewById(R.id.card_nav_reports_export)
        pbLoading = view.findViewById(R.id.pb_analytics_loading)
    }

    private fun setupListeners() {
        toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnRefresh.setOnClickListener {
            viewModel.refresh()
        }

        cardNavProjectProgress.setOnClickListener {
            val state = viewModel.uiState.value as? HodAnalyticsOverviewUiState.Success
            navigateToFragment(ProjectProgressAnalyticsFragment.newInstance(state?.selectedDepartmentId, state?.selectedAcademicPeriodId))
        }

        cardNavFacultyWorkload.setOnClickListener {
            val state = viewModel.uiState.value as? HodAnalyticsOverviewUiState.Success
            navigateToFragment(FacultyWorkloadAnalyticsFragment.newInstance(state?.selectedDepartmentId, state?.selectedAcademicPeriodId))
        }

        cardNavReviewAnalytics.setOnClickListener {
            val state = viewModel.uiState.value as? HodAnalyticsOverviewUiState.Success
            navigateToFragment(ReviewAnalyticsFragment.newInstance(state?.selectedDepartmentId, state?.selectedAcademicPeriodId))
        }

        cardNavDeliverablesAnalytics.setOnClickListener {
            val state = viewModel.uiState.value as? HodAnalyticsOverviewUiState.Success
            navigateToFragment(DeliverableAnalyticsFragment.newInstance(state?.selectedDepartmentId, state?.selectedAcademicPeriodId))
        }

        cardNavAuditLogs.setOnClickListener {
            navigateToFragment(AuditLogsFragment.newInstance())
        }

        cardNavReportsExport.setOnClickListener {
            val state = viewModel.uiState.value as? HodAnalyticsOverviewUiState.Success
            navigateToFragment(ReportsExportFragment.newInstance(state?.selectedDepartmentId, state?.selectedAcademicPeriodId))
        }
    }

    private fun navigateToFragment(fragment: Fragment) {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is HodAnalyticsOverviewUiState.Loading -> {
                            pbLoading.visibility = View.VISIBLE
                        }
                        is HodAnalyticsOverviewUiState.Success -> {
                            pbLoading.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                            renderSuccessState(state)
                        }
                        is HodAnalyticsOverviewUiState.Error -> {
                            pbLoading.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun renderSuccessState(state: HodAnalyticsOverviewUiState.Success) {
        val summary = state.summary
        tvOverviewDeptName.text = summary.departmentName ?: "All Departments"
        tvOverviewPeriodName.text = summary.academicPeriodName ?: "Active Academic Periods"

        tvKpiTotalStudents.text = summary.totalStudents.toString()
        tvKpiTotalFaculty.text = summary.totalFaculty.toString()
        tvKpiActiveTeams.text = summary.activeTeams.toString()
        tvKpiActiveProjects.text = summary.activeProjects.toString()
        tvKpiWithGuide.text = summary.projectsWithGuide.toString()
        tvKpiWithoutGuide.text = summary.projectsWithoutGuide.toString()
        tvKpiPendingGuideReq.text = summary.pendingGuideRequests.toString()
        tvKpiPendingEvals.text = summary.pendingEvaluations.toString()
        tvKpiPublishedResults.text = summary.publishedResults.toString()
        tvKpiOverdueSubmissions.text = summary.overdueSubmissions.toString()

        setupSpinners(state)
    }

    private fun setupSpinners(state: HodAnalyticsOverviewUiState.Success) {
        if (isUpdatingSpinners) return
        isUpdatingSpinners = true

        val deptOptions = mutableListOf("All Departments")
        deptOptions.addAll(state.departments.map { it.name })
        val deptAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, deptOptions)
        spinnerDepartment.adapter = deptAdapter

        val selectedDeptIndex = if (state.selectedDepartmentId != null) {
            val idx = state.departments.indexOfFirst { it.id == state.selectedDepartmentId }
            if (idx >= 0) idx + 1 else 0
        } else 0
        spinnerDepartment.setSelection(selectedDeptIndex, false)

        spinnerDepartment.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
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
        spinnerAcademicPeriod.adapter = periodAdapter

        val selectedPeriodIndex = if (state.selectedAcademicPeriodId != null) {
            val idx = state.academicPeriods.indexOfFirst { it.id == state.selectedAcademicPeriodId }
            if (idx >= 0) idx + 1 else 0
        } else 0
        spinnerAcademicPeriod.setSelection(selectedPeriodIndex, false)

        spinnerAcademicPeriod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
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

        fun newInstance(departmentId: String? = null, academicPeriodId: String? = null): HodAnalyticsOverviewFragment {
            return HodAnalyticsOverviewFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_DEPT_ID, departmentId)
                    putString(ARG_PERIOD_ID, academicPeriodId)
                }
            }
        }
    }
}
