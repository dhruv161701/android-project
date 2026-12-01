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
import com.google.android.material.chip.ChipGroup
import com.marwadiuniversity.projam.R
import kotlinx.coroutines.launch

class ReviewAnalyticsFragment : Fragment() {

    private val viewModel: ReviewAnalyticsViewModel by viewModels {
        ReviewAnalyticsViewModel.Factory(
            context = requireContext(),
            departmentId = arguments?.getString(ARG_DEPT_ID),
            academicPeriodId = arguments?.getString(ARG_PERIOD_ID)
        )
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var btnRefresh: ImageButton
    private lateinit var spinnerDept: Spinner
    private lateinit var spinnerPeriod: Spinner

    private lateinit var tvReviewTotalRounds: TextView
    private lateinit var tvReviewEvalCompletion: TextView
    private lateinit var tvReviewPendingEvals: TextView
    private lateinit var tvReviewPublishedResults: TextView

    private lateinit var chipGroupStatus: ChipGroup
    private lateinit var rvReviewRounds: RecyclerView
    private lateinit var tvEmptyReviewRounds: TextView
    private lateinit var pbLoading: ProgressBar

    private lateinit var adapter: ReviewRoundAnalyticsAdapter
    private var isUpdatingSpinners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_review_analytics, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        toolbar = view.findViewById(R.id.toolbar_review_analytics)
        btnRefresh = view.findViewById(R.id.btn_refresh_review_analytics)
        spinnerDept = view.findViewById(R.id.spinner_review_dept)
        spinnerPeriod = view.findViewById(R.id.spinner_review_period)

        tvReviewTotalRounds = view.findViewById(R.id.tv_review_total_rounds)
        tvReviewEvalCompletion = view.findViewById(R.id.tv_review_eval_completion)
        tvReviewPendingEvals = view.findViewById(R.id.tv_review_pending_evals)
        tvReviewPublishedResults = view.findViewById(R.id.tv_review_published_results)

        chipGroupStatus = view.findViewById(R.id.chip_group_review_status)
        rvReviewRounds = view.findViewById(R.id.rv_review_rounds_analytics)
        tvEmptyReviewRounds = view.findViewById(R.id.tv_empty_review_rounds)
        pbLoading = view.findViewById(R.id.pb_review_loading)

        adapter = ReviewRoundAnalyticsAdapter(onItemClick = {})
        rvReviewRounds.layoutManager = LinearLayoutManager(requireContext())
        rvReviewRounds.adapter = adapter
    }

    private fun setupListeners() {
        toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnRefresh.setOnClickListener {
            viewModel.refresh()
        }

        chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            val status = when {
                checkedIds.contains(R.id.chip_review_scheduled) -> "scheduled"
                checkedIds.contains(R.id.chip_review_in_progress) -> "in_progress"
                checkedIds.contains(R.id.chip_review_completed) -> "completed"
                else -> "ALL"
            }
            viewModel.setStatusFilter(status)
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is ReviewAnalyticsUiState.Loading -> {
                            pbLoading.visibility = View.VISIBLE
                        }
                        is ReviewAnalyticsUiState.Success -> {
                            pbLoading.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                            renderSuccessState(state)
                        }
                        is ReviewAnalyticsUiState.Error -> {
                            pbLoading.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun renderSuccessState(state: ReviewAnalyticsUiState.Success) {
        val data = state.reviewData
        tvReviewTotalRounds.text = "${data.totalRounds} Rounds"
        tvReviewEvalCompletion.text = "${data.overallEvaluationCompletionPercentage}%"
        tvReviewPendingEvals.text = data.totalPendingEvaluations.toString()
        tvReviewPublishedResults.text = data.totalPublishedResults.toString()

        adapter.submitList(state.filteredRounds)
        tvEmptyReviewRounds.visibility = if (state.filteredRounds.isEmpty()) View.VISIBLE else View.GONE

        setupSpinners(state)
    }

    private fun setupSpinners(state: ReviewAnalyticsUiState.Success) {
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

        fun newInstance(departmentId: String? = null, academicPeriodId: String? = null): ReviewAnalyticsFragment {
            return ReviewAnalyticsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_DEPT_ID, departmentId)
                    putString(ARG_PERIOD_ID, academicPeriodId)
                }
            }
        }
    }
}
