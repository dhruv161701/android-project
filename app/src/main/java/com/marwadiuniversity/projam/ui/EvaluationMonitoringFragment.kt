package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.tabs.TabLayout
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentEvaluationMonitoringBinding
import com.marwadiuniversity.projam.model.ResultStatus
import kotlinx.coroutines.launch

class EvaluationMonitoringFragment : Fragment() {

    private var _binding: FragmentEvaluationMonitoringBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val roundId: String by lazy {
        arguments?.getString(ARG_ROUND_ID) ?: ""
    }

    private val viewModel: EvaluationMonitoringViewModel by viewModels {
        EvaluationMonitoringViewModel.Factory(requireContext(), roundId)
    }

    private lateinit var teamsAdapter: MonitoringTeamsAdapter
    private lateinit var reviewersAdapter: MonitoringReviewersAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEvaluationMonitoringBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerViews()
        setupListeners()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnToolbarRefresh.setOnClickListener {
            viewModel.loadMonitoring()
        }
    }

    private fun setupRecyclerViews() {
        teamsAdapter = MonitoringTeamsAdapter()
        binding.rvTeamsMonitoring.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = teamsAdapter
        }

        reviewersAdapter = MonitoringReviewersAdapter()
        binding.rvReviewersMonitoring.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = reviewersAdapter
        }
    }

    private fun setupListeners() {
        binding.tabLayoutMonitoring.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                val position = tab?.position ?: 0
                viewModel.setTab(position)
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.btnFinalize.setOnClickListener {
            confirmFinalize()
        }

        binding.btnPublish.setOnClickListener {
            confirmPublish()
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

    private fun renderState(state: EvaluationMonitoringUiState) {
        when (state) {
            is EvaluationMonitoringUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.tvErrorBanner.visibility = View.GONE
                binding.tvSuccessBanner.visibility = View.GONE
            }
            is EvaluationMonitoringUiState.Success -> {
                binding.progressBar.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE

                val data = state.monitoring
                binding.tvRoundTitle.text = data.roundName

                // Overall Stats
                binding.tvStatOverallTeams.text = data.overall.totalTeams.toString()
                binding.tvStatOverallStudents.text = data.overall.totalStudents.toString()
                binding.tvStatOverallSubmitted.text = data.overall.submittedEvaluations.toString()
                binding.tvStatOverallMissing.text = data.overall.missingEvaluations.toString()

                val pct = data.overall.completionPercentage.toInt()
                binding.pbOverallProgress.progress = pct
                binding.tvOverallPercentage.text = String.format("%.1f%%", data.overall.completionPercentage)

                // Readiness Badge & Action Buttons
                val context = requireContext()
                when (data.statusEnum) {
                    ResultStatus.PUBLISHED -> {
                        binding.tvReadinessBadge.text = "Published"
                        binding.tvReadinessBadge.setBackgroundResource(R.drawable.bg_status_badge_published)
                        binding.tvReadinessBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                        binding.btnFinalize.visibility = View.GONE
                        binding.btnPublish.visibility = View.GONE
                    }
                    ResultStatus.FINALIZED -> {
                        binding.tvReadinessBadge.text = "Finalized"
                        binding.tvReadinessBadge.setBackgroundResource(R.drawable.bg_status_badge_finalized)
                        binding.tvReadinessBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                        binding.btnFinalize.visibility = View.GONE
                        binding.btnPublish.visibility = View.VISIBLE
                        binding.btnPublish.isEnabled = true
                    }
                    ResultStatus.READY_FOR_VERIFICATION, ResultStatus.IN_PROGRESS -> {
                        if (data.overall.isReadyForFinalization) {
                            binding.tvReadinessBadge.text = "Ready for Verification"
                            binding.tvReadinessBadge.setBackgroundResource(R.drawable.bg_status_badge_completed)
                            binding.tvReadinessBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                            binding.btnFinalize.visibility = View.VISIBLE
                            binding.btnFinalize.isEnabled = true
                        } else {
                            binding.tvReadinessBadge.text = "In Progress"
                            binding.tvReadinessBadge.setBackgroundResource(R.drawable.bg_status_badge_in_progress)
                            binding.tvReadinessBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                            binding.btnFinalize.visibility = View.VISIBLE
                            binding.btnFinalize.isEnabled = false
                        }
                        binding.btnPublish.visibility = View.GONE
                    }
                    ResultStatus.PENDING -> {
                        binding.tvReadinessBadge.text = "Pending"
                        binding.tvReadinessBadge.setBackgroundResource(R.drawable.bg_status_badge_pending)
                        binding.btnFinalize.visibility = View.GONE
                        binding.btnPublish.visibility = View.GONE
                    }
                }

                // Render banner messages
                if (!state.actionSuccessMessage.isNullOrBlank()) {
                    binding.tvSuccessBanner.text = state.actionSuccessMessage
                    binding.tvSuccessBanner.visibility = View.VISIBLE
                } else {
                    binding.tvSuccessBanner.visibility = View.GONE
                }

                if (!state.actionErrorMessage.isNullOrBlank()) {
                    binding.tvErrorBanner.text = state.actionErrorMessage
                    binding.tvErrorBanner.visibility = View.VISIBLE
                } else {
                    binding.tvErrorBanner.visibility = View.GONE
                }

                // Tab selection
                if (binding.tabLayoutMonitoring.selectedTabPosition != state.selectedTab) {
                    binding.tabLayoutMonitoring.getTabAt(state.selectedTab)?.select()
                }

                if (state.selectedTab == 0) {
                    binding.rvTeamsMonitoring.visibility = View.VISIBLE
                    binding.rvReviewersMonitoring.visibility = View.GONE
                    teamsAdapter.submitList(data.teams)
                } else {
                    binding.rvTeamsMonitoring.visibility = View.GONE
                    binding.rvReviewersMonitoring.visibility = View.VISIBLE
                    reviewersAdapter.submitList(data.reviewers)
                }
            }
            is EvaluationMonitoringUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                binding.tvErrorBanner.text = state.message
                binding.tvErrorBanner.visibility = View.VISIBLE
                binding.tvSuccessBanner.visibility = View.GONE
            }
        }
    }

    private fun confirmFinalize() {
        AlertDialog.Builder(requireContext())
            .setTitle("Finalize Review Results")
            .setMessage("Are you sure you want to finalize and lock results for this review round? Scores will be permanently calculated and frozen.")
            .setPositiveButton("Finalize") { _, _ ->
                val hodUser = (authViewModel.uiState.value as? AuthUiState.HodPanel)?.user
                viewModel.finalizeResults(hodUser?.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmPublish() {
        AlertDialog.Builder(requireContext())
            .setTitle("Publish Results Officially")
            .setMessage("Are you sure you want to publish these review results to all evaluated students? Results will become immediately visible in the student portal.")
            .setPositiveButton("Publish") { _, _ ->
                val hodUser = (authViewModel.uiState.value as? AuthUiState.HodPanel)?.user
                viewModel.publishResults(hodUser?.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_ROUND_ID = "arg_round_id"

        fun newInstance(roundId: String): EvaluationMonitoringFragment {
            return EvaluationMonitoringFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_ROUND_ID, roundId)
                }
            }
        }
    }
}
