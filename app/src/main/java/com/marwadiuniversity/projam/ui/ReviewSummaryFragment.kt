package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.marwadiuniversity.projam.databinding.FragmentReviewSummaryBinding
import com.marwadiuniversity.projam.data.SupabaseClientProvider
import com.marwadiuniversity.projam.model.SessionEvaluationSummary
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

class ReviewSummaryFragment : Fragment() {

    private var _binding: FragmentReviewSummaryBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val scheduleId: String by lazy {
        arguments?.getString(ARG_SCHEDULE_ID) ?: ""
    }

    private val viewModel: ReviewSummaryViewModel by viewModels {
        val currentUserId = (authViewModel.uiState.value as? AuthUiState.FacultyPanel)?.user?.id
            ?: (authViewModel.uiState.value as? AuthUiState.ReviewPanelFaculty)?.user?.id
            ?: SupabaseClientProvider.client.auth.currentUserOrNull()?.id
        ReviewSummaryViewModel.Factory(requireContext(), scheduleId, currentUserId)
    }

    private lateinit var summaryAdapter: SummaryStudentsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReviewSummaryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerView()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

    private fun setupRecyclerView() {
        summaryAdapter = SummaryStudentsAdapter()
        binding.rvSummaryStudents.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = summaryAdapter
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: ReviewSummaryUiState) {
        when (state) {
            is ReviewSummaryUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
            }
            is ReviewSummaryUiState.Success -> {
                binding.progressBar.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                bindSummary(state.summary)
            }
            is ReviewSummaryUiState.Error -> {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun bindSummary(summary: SessionEvaluationSummary) {
        binding.tvProgressHeadline.text = "${summary.studentsSubmitted} of ${summary.totalStudentsAssigned} Students Evaluated (${summary.progressPercentage}%)"
        binding.indicatorProgress.progress = summary.progressPercentage

        binding.tvSubmittedCount.text = summary.studentsSubmitted.toString()
        binding.tvDraftCount.text = summary.studentsDraft.toString()
        binding.tvAwaitingCount.text = summary.studentsAwaiting.toString()

        summaryAdapter.submitList(summary.students)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SCHEDULE_ID = "arg_schedule_id"

        fun newInstance(scheduleId: String): ReviewSummaryFragment {
            return ReviewSummaryFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_SCHEDULE_ID, scheduleId)
                }
            }
        }
    }
}
