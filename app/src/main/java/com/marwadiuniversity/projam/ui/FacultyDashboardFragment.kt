package com.marwadiuniversity.projam.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentFacultyDashboardBinding
import com.marwadiuniversity.projam.model.AssignedProject
import kotlinx.coroutines.launch

class FacultyDashboardFragment : Fragment() {

    private var _binding: FragmentFacultyDashboardBinding? = null
    private val binding get() = _binding!!

    private val viewModel: FacultyDashboardViewModel by activityViewModels {
        FacultyDashboardViewModel.Factory(requireContext())
    }

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private lateinit var projectsAdapter: AssignedProjectsAdapter
    private lateinit var meetingsAdapter: MeetingRecordsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFacultyDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupAdapters()
        setupListeners()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        // Refresh dashboard when returning from child screens
        viewModel.loadDashboard(silent = true)
    }

    private fun setupAdapters() {
        projectsAdapter = AssignedProjectsAdapter { project ->
            openProjectMonitoring(project)
        }
        binding.rvDashboardAssignedProjects.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = projectsAdapter
        }

        meetingsAdapter = MeetingRecordsAdapter(
            isFacultyGuide = false, // Read-only summary in dashboard
            onEditClicked = {},
            onDeleteClicked = {}
        )
        binding.rvDashboardRecentMeetings.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = meetingsAdapter
        }
    }

    private fun setupListeners() {
        binding.btnFacultyDashboardLogout.setOnClickListener {
            confirmSignOut()
        }

        binding.btnFacultyDashboardLogout.setOnLongClickListener {
            showRoleSwitchDialog()
            true
        }

        binding.btnFacultyNotifications.setOnClickListener {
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

        binding.btnDashboardAssignedProjects.setOnClickListener {
            openAllAssignedProjects()
        }

        binding.btnViewAllAssignedProjects.setOnClickListener {
            openAllAssignedProjects()
        }

        binding.btnDashboardRequestsInbox.setOnClickListener {
            openGuideRequestsInbox()
        }

        binding.btnEmptyCheckInbox.setOnClickListener {
            openGuideRequestsInbox()
        }

        binding.btnDashboardDeliverables.setOnClickListener {
            val facultyId = viewModel.uiState.value.facultyProfile?.id ?: ""
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, GuideDeliverablesFragment.newInstance(facultyId))
                .addToBackStack(null)
                .commit()
        }

        binding.btnEnterReviewPanel.setOnClickListener {
            openReviewPanel()
        }
        binding.cardFacultyReviewPanel.setOnClickListener {
            openReviewPanel()
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: FacultyDashboardUiState) {
        binding.progressFacultyDashboard.isVisible = state.isLoading

        state.errorMessage?.let { msg ->
            Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
        }

        // Faculty Profile Header
        val profile = state.facultyProfile
        if (profile != null) {
            val name = profile.name.ifBlank { "Faculty Mentor" }
            binding.tvFacultyDashboardGreeting.text = "Welcome, $name"

            if (!profile.avatarUrl.isNullOrBlank()) {
                binding.ivFacultyDashboardAvatar.load(profile.avatarUrl) {
                    crossfade(true)
                    transformations(CircleCropTransformation())
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                }
            } else {
                binding.ivFacultyDashboardAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }
        }

        // Overview Stats
        val overview = state.overview
        binding.tvStatAssignedTeams.text = overview.totalAssignedTeams.toString()
        binding.tvStatActiveProjects.text = overview.totalActiveProjects.toString()
        binding.tvStatNearingCompletion.text = overview.projectsNearingCompletion.toString()
        binding.tvStatTotalMeetings.text = overview.totalMeetingsCount.toString()

        // Assigned Projects List Preview (up to 3 items)
        val previewProjects = overview.assignedProjects.take(3)
        projectsAdapter.submitList(previewProjects)

        val hasProjects = overview.assignedProjects.isNotEmpty()
        binding.layoutDashboardEmptyProjects.isVisible = !hasProjects && !state.isLoading
        binding.rvDashboardAssignedProjects.isVisible = hasProjects

        // Recent Meetings List Preview (up to 3 items)
        val recentMeetings = overview.recentMeetings.take(3)
        meetingsAdapter.submitList(recentMeetings)

        val hasMeetings = recentMeetings.isNotEmpty()
        binding.tvDashboardEmptyMeetings.isVisible = !hasMeetings && !state.isLoading
        binding.rvDashboardRecentMeetings.isVisible = hasMeetings

        // Review Panel Card Date & Time Controlled State
        val reviewStatus = state.reviewScheduleStatus
        binding.tvReviewScheduleInfo.text = reviewStatus.statusMessage
        if (!reviewStatus.roundName.isNullOrBlank()) {
            binding.tvReviewRoundTitle.text = reviewStatus.roundName
            binding.tvReviewRoundTitle.visibility = View.VISIBLE
        } else {
            binding.tvReviewRoundTitle.visibility = View.GONE
        }

        when (reviewStatus.statusCode.uppercase()) {
            "ACTIVE" -> {
                binding.tvReviewStatusBadge.text = "ACTIVE SESSION"
                binding.tvReviewStatusBadge.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_status_badge_completed)
                binding.tvReviewStatusBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.success))
                binding.btnEnterReviewPanel.isEnabled = true
                binding.btnEnterReviewPanel.text = "Enter Active Review Session"
                binding.btnEnterReviewPanel.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.success))
            }
            "UPCOMING" -> {
                binding.tvReviewStatusBadge.text = "SCHEDULED"
                binding.tvReviewStatusBadge.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_status_badge_pending)
                binding.tvReviewStatusBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_warm_saffron))
                binding.btnEnterReviewPanel.isEnabled = false
                binding.btnEnterReviewPanel.text = "Review Scheduled (${reviewStatus.displayDate ?: "Upcoming"})"
                binding.btnEnterReviewPanel.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.card_border))
            }
            "ENDED" -> {
                binding.tvReviewStatusBadge.text = "CONCLUDED"
                binding.tvReviewStatusBadge.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_status_badge_draft)
                binding.tvReviewStatusBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.secondary_text))
                binding.btnEnterReviewPanel.isEnabled = false
                binding.btnEnterReviewPanel.text = "Review Session Concluded"
                binding.btnEnterReviewPanel.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.card_border))
            }
            else -> {
                binding.tvReviewStatusBadge.text = "NO SESSIONS"
                binding.tvReviewStatusBadge.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_status_badge_draft)
                binding.tvReviewStatusBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.secondary_text))
                binding.btnEnterReviewPanel.isEnabled = false
                binding.btnEnterReviewPanel.text = "No Scheduled Reviews"
                binding.btnEnterReviewPanel.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.card_border))
            }
        }
    }

    private fun openReviewPanel() {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, ReviewerDashboardFragment.newInstance())
            .addToBackStack(null)
            .commit()
    }

    private fun openProjectMonitoring(project: AssignedProject) {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(
                R.id.fragment_container,
                ProjectMonitoringFragment.newInstance(project.projectId)
            )
            .addToBackStack(null)
            .commit()
    }

    private fun openAllAssignedProjects() {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, AssignedProjectsFragment.newInstance())
            .addToBackStack(null)
            .commit()
    }

    private fun openGuideRequestsInbox() {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, FacultyRequestsInboxFragment.newInstance())
            .addToBackStack(null)
            .commit()
    }

    private fun confirmSignOut() {
        AlertDialog.Builder(requireContext())
            .setTitle("Sign Out")
            .setMessage("Are you sure you want to sign out of your faculty account?")
            .setPositiveButton("Sign Out") { _, _ ->
                authViewModel.signOut()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRoleSwitchDialog() {
        val roles = arrayOf("Student Panel", "Faculty Panel", "HOD Panel")
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("Switch Panel (Dev Testing)")
            .setItems(roles) { _, which ->
                val targetRole = when (which) {
                    0 -> com.marwadiuniversity.projam.model.UserRole.STUDENT
                    1 -> com.marwadiuniversity.projam.model.UserRole.FACULTY
                    else -> com.marwadiuniversity.projam.model.UserRole.HOD
                }
                authViewModel.switchRoleDev(targetRole)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = FacultyDashboardFragment()
    }
}
