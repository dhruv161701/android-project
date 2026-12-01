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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.marwadiuniversity.projam.R
import kotlinx.coroutines.launch

class DeliverableAnalyticsFragment : Fragment() {

    private val viewModel: DeliverableAnalyticsViewModel by viewModels {
        DeliverableAnalyticsViewModel.Factory(
            context = requireContext(),
            departmentId = arguments?.getString(ARG_DEPT_ID),
            academicPeriodId = arguments?.getString(ARG_PERIOD_ID)
        )
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var btnRefresh: ImageButton
    private lateinit var spinnerDept: Spinner
    private lateinit var spinnerPeriod: Spinner

    private lateinit var tvCompliancePercent: TextView
    private lateinit var pbComplianceGauge: ProgressBar
    private lateinit var tvDelivSubmitted: TextView
    private lateinit var tvDelivAccepted: TextView
    private lateinit var tvDelivRevision: TextView
    private lateinit var tvDelivOverdue: TextView

    private lateinit var rvOverdueSubmissions: RecyclerView
    private lateinit var tvEmptyOverdue: TextView
    private lateinit var pbLoading: ProgressBar

    private lateinit var adapter: OverdueDeliverablesAdapter
    private var isUpdatingSpinners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_deliverable_analytics, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        toolbar = view.findViewById(R.id.toolbar_deliverable_analytics)
        btnRefresh = view.findViewById(R.id.btn_refresh_deliverable_analytics)
        spinnerDept = view.findViewById(R.id.spinner_deliv_dept)
        spinnerPeriod = view.findViewById(R.id.spinner_deliv_period)

        tvCompliancePercent = view.findViewById(R.id.tv_compliance_percent)
        pbComplianceGauge = view.findViewById(R.id.pb_compliance_gauge)
        tvDelivSubmitted = view.findViewById(R.id.tv_deliv_submitted)
        tvDelivAccepted = view.findViewById(R.id.tv_deliv_accepted)
        tvDelivRevision = view.findViewById(R.id.tv_deliv_revision)
        tvDelivOverdue = view.findViewById(R.id.tv_deliv_overdue)

        rvOverdueSubmissions = view.findViewById(R.id.rv_overdue_submissions)
        tvEmptyOverdue = view.findViewById(R.id.tv_empty_overdue)
        pbLoading = view.findViewById(R.id.pb_deliverables_loading)

        adapter = OverdueDeliverablesAdapter(onItemClick = {})
        rvOverdueSubmissions.layoutManager = LinearLayoutManager(requireContext())
        rvOverdueSubmissions.adapter = adapter
    }

    private fun setupListeners() {
        toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnRefresh.setOnClickListener {
            viewModel.refresh()
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is DeliverableAnalyticsUiState.Loading -> {
                            pbLoading.visibility = View.VISIBLE
                        }
                        is DeliverableAnalyticsUiState.Success -> {
                            pbLoading.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                            renderSuccessState(state)
                        }
                        is DeliverableAnalyticsUiState.Error -> {
                            pbLoading.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun renderSuccessState(state: DeliverableAnalyticsUiState.Success) {
        val data = state.deliverableData
        val percent = data.complianceRatePercentage
        tvCompliancePercent.text = "$percent% (${data.acceptedCount}/${data.totalRequiredDeliverables})"
        pbComplianceGauge.progress = percent

        tvDelivSubmitted.text = data.submittedCount.toString()
        tvDelivAccepted.text = data.acceptedCount.toString()
        tvDelivRevision.text = data.revisionRequestedCount.toString()
        tvDelivOverdue.text = data.lateCount.toString()

        adapter.submitList(state.filteredOverdueList)
        tvEmptyOverdue.visibility = if (state.filteredOverdueList.isEmpty()) View.VISIBLE else View.GONE

        setupSpinners(state)
    }

    private fun setupSpinners(state: DeliverableAnalyticsUiState.Success) {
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

        fun newInstance(departmentId: String? = null, academicPeriodId: String? = null): DeliverableAnalyticsFragment {
            return DeliverableAnalyticsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_DEPT_ID, departmentId)
                    putString(ARG_PERIOD_ID, academicPeriodId)
                }
            }
        }
    }
}
