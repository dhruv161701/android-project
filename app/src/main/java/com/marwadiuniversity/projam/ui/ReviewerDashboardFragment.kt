package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.data.SupabaseClientProvider
import com.marwadiuniversity.projam.databinding.FragmentReviewerDashboardBinding
import com.marwadiuniversity.projam.model.ReviewerSession
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

class ReviewerDashboardFragment : Fragment() {

    private var _binding: FragmentReviewerDashboardBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val viewModel: ReviewerDashboardViewModel by viewModels {
        val currentUserId = (authViewModel.uiState.value as? AuthUiState.FacultyPanel)?.user?.id
            ?: (authViewModel.uiState.value as? AuthUiState.ReviewPanelFaculty)?.user?.id
            ?: com.marwadiuniversity.projam.data.SupabaseClientProvider.client.auth.currentUserOrNull()?.id
        ReviewerDashboardViewModel.Factory(requireContext(), currentUserId)
    }

    private lateinit var sessionsAdapter: ReviewerSessionsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReviewerDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }

        setupRecyclerView()
        setupListeners()
        observeUiState()
    }

    private fun setupRecyclerView() {
        sessionsAdapter = ReviewerSessionsAdapter { session ->
            openSessionDetails(session)
        }
        binding.rvReviewerSessions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = sessionsAdapter
        }
    }

    private fun setupListeners() {
        binding.btnLogout.setOnClickListener {
            authViewModel.signOut()
        }

        binding.btnReviewerNotifications.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, NotificationCenterFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        binding.chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when {
                checkedIds.contains(R.id.chip_pending) -> "pending"
                checkedIds.contains(R.id.chip_completed) -> "completed"
                else -> "all"
            }
            viewModel.filterByStatus(filter)
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.searchSessions(s?.toString() ?: "")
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

    private fun renderState(state: ReviewerDashboardUiState) {
        when (state) {
            is ReviewerDashboardUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.tvErrorBanner.visibility = View.GONE
            }
            is ReviewerDashboardUiState.Success -> {
                binding.progressBar.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE

                // Render stats
                binding.tvStatTotalSessions.text = state.stats.totalAssignedSessions.toString()
                binding.tvStatTodaySessions.text = state.stats.todaySessions.toString()
                binding.tvStatUpcomingSessions.text = state.stats.upcomingSessions.toString()
                binding.tvStatCompletedEvals.text = state.stats.completedEvaluations.toString()
                binding.tvStatPendingEvals.text = state.stats.pendingEvaluations.toString()

                val displayedList = state.filteredSessions
                sessionsAdapter.submitList(displayedList)

                // Date-gated banner: Show Review Partner and remaining teams ONLY if today date = review date
                val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                val todaySessions = state.sessions.filter { it.scheduledDate?.trim() == todayStr }

                if (todaySessions.isNotEmpty()) {
                    binding.cardActiveReviewBanner.visibility = View.VISIBLE
                    val firstToday = todaySessions.first()
                    binding.tvActiveBannerDate.text = "TODAY'S REVIEW SESSION • ${firstToday.scheduledDate}"

                    val partnerName = todaySessions.mapNotNull { it.reviewPartnerName?.takeIf { name -> name.isNotBlank() } }.firstOrNull()
                    if (partnerName != null) {
                        binding.tvActiveBannerPartner.text = "Review Partner: $partnerName"
                        binding.tvActiveBannerPartner.visibility = View.VISIBLE
                    } else {
                        binding.tvActiveBannerPartner.text = "Review Panel Session"
                    }

                    val remainingTeams = todaySessions.filter { !it.isEvaluated && !it.isGuide }
                    if (remainingTeams.isNotEmpty()) {
                        val teamNames = remainingTeams.joinToString(", ") { it.teamName }
                        binding.tvActiveBannerRemaining.text = "${remainingTeams.size} Team(s) Remaining to Review: $teamNames"
                    } else {
                        binding.tvActiveBannerRemaining.text = "All today's evaluations completed by you! (Guided teams evaluated by partner)"
                    }
                } else {
                    binding.cardActiveReviewBanner.visibility = View.GONE
                }

                if (displayedList.isEmpty()) {
                    binding.layoutEmptyState.visibility = View.VISIBLE
                    binding.rvReviewerSessions.visibility = View.GONE
                } else {
                    binding.layoutEmptyState.visibility = View.GONE
                    binding.rvReviewerSessions.visibility = View.VISIBLE
                }

                if (!state.userMessage.isNullOrBlank()) {
                    binding.tvErrorBanner.visibility = View.VISIBLE
                    binding.tvErrorBanner.text = state.userMessage
                } else {
                    binding.tvErrorBanner.visibility = View.GONE
                }
            }
            is ReviewerDashboardUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                binding.tvErrorBanner.visibility = View.VISIBLE
                binding.tvErrorBanner.text = state.message
            }
        }
    }

    private fun openSessionDetails(session: ReviewerSession) {
        val fragment = ReviewSessionDetailsFragment.newInstance(session.scheduleId)
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): ReviewerDashboardFragment {
            return ReviewerDashboardFragment()
        }
    }
}
