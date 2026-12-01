package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentHodResultDashboardBinding
import com.marwadiuniversity.projam.model.HodResultRoundItem
import kotlinx.coroutines.launch

class HodResultDashboardFragment : Fragment() {

    private var _binding: FragmentHodResultDashboardBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val viewModel: HodResultDashboardViewModel by viewModels {
        HodResultDashboardViewModel.Factory(requireContext(), null)
    }

    private lateinit var adapter: HodResultRoundsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHodResultDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerView()
        setupListeners()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnToolbarRefresh.setOnClickListener {
            viewModel.loadData()
        }
    }

    private fun setupRecyclerView() {
        adapter = HodResultRoundsAdapter(
            onMonitorClicked = { round ->
                openMonitoring(round)
            },
            onVerifyClicked = { round ->
                openVerification(round)
            },
            onFinalizeClicked = { round ->
                confirmFinalize(round)
            },
            onPublishClicked = { round ->
                confirmPublish(round)
            }
        )

        binding.rvResultRounds.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@HodResultDashboardFragment.adapter
        }
    }

    private fun setupListeners() {
        binding.chipGroupFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when {
                checkedIds.contains(R.id.chip_filter_in_progress) -> "in_progress"
                checkedIds.contains(R.id.chip_filter_ready) -> "ready_for_verification"
                checkedIds.contains(R.id.chip_filter_finalized) -> "finalized"
                checkedIds.contains(R.id.chip_filter_published) -> "published"
                else -> "ALL"
            }
            viewModel.setFilter(filter)
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.setSearchQuery(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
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

    private fun renderState(state: HodResultDashboardUiState) {
        when (state) {
            is HodResultDashboardUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.layoutEmptyState.visibility = View.GONE
                binding.tvErrorBanner.visibility = View.GONE
                binding.tvSuccessBanner.visibility = View.GONE
            }
            is HodResultDashboardUiState.Success -> {
                binding.progressBar.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE

                // Render stats
                binding.tvStatTotalRounds.text = state.stats.totalReviewRounds.toString()
                binding.tvStatAwaitingEval.text = state.stats.awaitingEvaluation.toString()
                binding.tvStatReadyVerification.text = state.stats.readyForVerification.toString()
                binding.tvStatAwaitingPublication.text = state.stats.awaitingPublication.toString()
                binding.tvStatPublished.text = state.stats.publishedReviews.toString()
                binding.tvStatStudentsPublished.text = state.stats.totalStudentsWithPublishedResults.toString()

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

                val filtered = state.filteredRounds
                adapter.submitList(filtered)

                if (filtered.isEmpty()) {
                    binding.layoutEmptyState.visibility = View.VISIBLE
                } else {
                    binding.layoutEmptyState.visibility = View.GONE
                }
            }
            is HodResultDashboardUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                binding.tvErrorBanner.text = state.message
                binding.tvErrorBanner.visibility = View.VISIBLE
                binding.tvSuccessBanner.visibility = View.GONE
            }
        }
    }

    private fun openMonitoring(round: HodResultRoundItem) {
        val fragment = EvaluationMonitoringFragment.newInstance(round.id)
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun openVerification(round: HodResultRoundItem) {
        val fragment = StudentResultVerificationFragment.newInstance(round.id, round.name)
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun confirmFinalize(round: HodResultRoundItem) {
        AlertDialog.Builder(requireContext())
            .setTitle("Finalize Review Results")
            .setMessage("Are you sure you want to finalize results for '${round.name}'? This will freeze all calculated scores and lock evaluations.")
            .setPositiveButton("Finalize") { _, _ ->
                val hodUser = (authViewModel.uiState.value as? AuthUiState.HodPanel)?.user
                viewModel.finalizeResults(round.id, hodUser?.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmPublish(round: HodResultRoundItem) {
        AlertDialog.Builder(requireContext())
            .setTitle("Publish Results to Students")
            .setMessage("Are you sure you want to publish results for '${round.name}'? All evaluated students will be able to view their verified marks in the student portal.")
            .setPositiveButton("Publish Officially") { _, _ ->
                val hodUser = (authViewModel.uiState.value as? AuthUiState.HodPanel)?.user
                viewModel.publishResults(round.id, hodUser?.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): HodResultDashboardFragment = HodResultDashboardFragment()
    }
}
