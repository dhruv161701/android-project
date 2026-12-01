package com.marwadiuniversity.projam.ui

import android.app.AlertDialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentStudentDashboardBinding
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.ResultRepositoryImpl
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.UserProfile
import kotlinx.coroutines.launch

class StudentDashboardFragment : Fragment() {

    private var _binding: FragmentStudentDashboardBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val studentViewModel: StudentViewModel by activityViewModels {
        StudentViewModel.Factory(requireContext())
    }

    private val chatViewModel: ChatViewModel by activityViewModels {
        ChatViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStudentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnStudentLogout.setOnClickListener {
            authViewModel.signOut()
        }

        binding.ivStudentAvatar.setOnLongClickListener {
            showRoleSwitchDialog()
            true
        }

        binding.btnRetryDashboard.setOnClickListener {
            studentViewModel.loadDashboard()
            chatViewModel.loadChatList()
        }

        binding.btnViewMyTeam.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, MyTeamFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        binding.btnCreateTeamDashboard.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, CreateTeamFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        val openInvitationsAction = View.OnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, InvitationsFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        binding.btnViewInvitations.setOnClickListener(openInvitationsAction)
        binding.cardInvitationsBanner.setOnClickListener(openInvitationsAction)

        val openChatAction = View.OnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, TeamChatListFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        binding.btnOpenTeamChat.setOnClickListener(openChatAction)
        binding.cardChatBanner.setOnClickListener(openChatAction)

        val openKanbanAction = View.OnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, KanbanBoardFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        binding.btnOpenKanban.setOnClickListener(openKanbanAction)
        binding.cardKanbanBanner.setOnClickListener(openKanbanAction)

        val openResultsAction = View.OnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, StudentResultsPortalFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        binding.btnOpenResults.setOnClickListener(openResultsAction)

        binding.btnStudentNotifications.setOnClickListener {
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
        binding.cardResultsBanner.setOnClickListener(openResultsAction)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    studentViewModel.dashboardState.collect { state ->
                        renderDashboardState(state)
                    }
                }

                launch {
                    chatViewModel.chatListState.collect { state ->
                        renderChatBannerState(state)
                    }
                }
            }
        }
    }

    private fun renderChatBannerState(state: TeamChatListUiState) {
        when (state) {
            is TeamChatListUiState.Success -> {
                val conv = state.conversation
                val lastMsg = conv.lastMessageText
                if (!lastMsg.isNullOrBlank()) {
                    val prefix = if (!conv.lastMessageSenderName.isNullOrBlank()) "${conv.lastMessageSenderName}: " else ""
                    binding.tvChatBannerSummary.text = "$prefix$lastMsg"
                } else {
                    binding.tvChatBannerSummary.text = "Collaborate in real time with your team"
                }

                if (conv.unreadCount > 0) {
                    binding.tvChatBannerBadge.isVisible = true
                    binding.tvChatBannerBadge.text = "${conv.unreadCount} New"
                } else {
                    binding.tvChatBannerBadge.isVisible = false
                }
            }
            is TeamChatListUiState.NoTeam -> {
                binding.tvChatBannerSummary.text = "Join or create a team to chat with teammates"
                binding.tvChatBannerBadge.isVisible = false
            }
            else -> {
                binding.tvChatBannerSummary.text = "Collaborate in real time with your team"
                binding.tvChatBannerBadge.isVisible = false
            }
        }
    }

    private fun renderDashboardState(state: StudentDashboardUiState) {
        when (state) {
            is StudentDashboardUiState.Loading -> {
                binding.progressDashboard.isVisible = true
                binding.layoutDashboardError.isVisible = false
                binding.layoutHasTeam.isVisible = false
                binding.layoutNoTeam.isVisible = false
            }

            is StudentDashboardUiState.HasTeam -> {
                binding.progressDashboard.isVisible = false
                binding.layoutDashboardError.isVisible = false
                binding.layoutHasTeam.isVisible = true
                binding.layoutNoTeam.isVisible = false

                bindUserProfile(state.student, hasActiveTeam = true)
                bindTeamDetails(state.teamDetails)

                // Team leaders cannot join other teams, so hide the invitations section for them
                if (state.teamDetails.isLeader) {
                    binding.cardInvitationsBanner.isVisible = false
                } else {
                    binding.cardInvitationsBanner.isVisible = true
                    bindInvitationsCount(state.pendingInvitationsCount)
                }
            }

            is StudentDashboardUiState.NoTeam -> {
                binding.progressDashboard.isVisible = false
                binding.layoutDashboardError.isVisible = false
                binding.layoutHasTeam.isVisible = false
                binding.layoutNoTeam.isVisible = true
                binding.cardInvitationsBanner.isVisible = true

                bindUserProfile(state.student, hasActiveTeam = false)
                bindInvitationsCount(state.pendingInvitationsCount)
            }

            is StudentDashboardUiState.Error -> {
                binding.progressDashboard.isVisible = false
                binding.layoutDashboardError.isVisible = true
                binding.tvDashboardError.text = state.message
                binding.layoutHasTeam.isVisible = false
                binding.layoutNoTeam.isVisible = false

                state.student?.let { bindUserProfile(it, hasActiveTeam = false) }
            }
        }
        updateResultsBanner()
    }

    private fun updateResultsBanner() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val studentId = (authViewModel.uiState.value as? AuthUiState.StudentPanel)?.user?.id
                val repo = ResultRepositoryImpl(devRolePreferences = DevRolePreferences.getInstance(requireContext()))
                val result = repo.getStudentPublishedResults(studentId)
                val list = result.getOrNull() ?: emptyList()
                val topResult = list.firstOrNull()
                if (topResult != null) {
                    val scoreText = String.format(java.util.Locale.US, "%.1f / %.0f (%.1f%%)", topResult.totalObtainedMarks, topResult.maxPossibleMarks, topResult.percentage)
                    binding.tvResultsBannerSummary.text = "${topResult.reviewName}: $scoreText • Official Marks Available"
                    binding.tvResultsBannerSummary.setTextColor(requireContext().getColor(R.color.primary_warm_saffron))
                    binding.btnOpenResults.text = "View (${topResult.percentage.toInt()}%)"
                } else {
                    binding.tvResultsBannerSummary.text = "No published review results yet"
                    binding.tvResultsBannerSummary.setTextColor(requireContext().getColor(R.color.secondary_text))
                    binding.btnOpenResults.text = "Results"
                }
            } catch (_: Exception) {}
        }
    }

    private fun bindInvitationsCount(count: Int) {
        if (count > 0) {
            binding.tvPendingInvitationsBadge.isVisible = true
            binding.tvPendingInvitationsBadge.text = if (count == 1) "1 Pending" else "$count Pending"
            binding.tvInvitationsSummary.text = "You have $count pending invitation(s) to join a team"
            binding.tvInvitationsSummary.setTextColor(requireContext().getColor(R.color.primary_warm_saffron))
        } else {
            binding.tvPendingInvitationsBadge.isVisible = false
            binding.tvInvitationsSummary.text = "Check invitations to join other teams"
            binding.tvInvitationsSummary.setTextColor(requireContext().getColor(R.color.secondary_text))
        }
    }

    private fun bindUserProfile(user: UserProfile, hasActiveTeam: Boolean) {
        val firstName = user.name.split(" ").firstOrNull() ?: user.name
        binding.tvStudentName.text = "Welcome, $firstName!"
        binding.tvStudentEmail.text = user.email

        val dept = user.department?.ifBlank { "Computer Engineering" } ?: "Computer Engineering"
        if (hasActiveTeam) {
            binding.tvStudentDepartment.text = "🔒 $dept"
            binding.tvStudentDepartment.setOnClickListener {
                AlertDialog.Builder(requireContext())
                    .setTitle("Department Locked")
                    .setMessage("You cannot change your department because you are an active member of a project team. Leave your team first to switch departments.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        } else {
            binding.tvStudentDepartment.text = "$dept ✎"
            binding.tvStudentDepartment.setOnClickListener {
                showChangeDepartmentDialog(dept)
            }
        }

        val avatar = user.avatarUrl
        if (!avatar.isNullOrBlank()) {
            binding.ivStudentAvatar.load(avatar) {
                crossfade(true)
                transformations(CircleCropTransformation())
                placeholder(R.drawable.ic_user_avatar_placeholder)
                error(R.drawable.ic_user_avatar_placeholder)
            }
        } else {
            binding.ivStudentAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
        }
    }

    private fun showChangeDepartmentDialog(currentDept: String) {
        val departments = CompleteProfileFragment.STANDARD_DEPARTMENTS
        var selectedIdx = departments.indexOf(currentDept).coerceAtLeast(0)

        AlertDialog.Builder(requireContext())
            .setTitle("Select Department")
            .setSingleChoiceItems(departments.toTypedArray(), selectedIdx) { _, which ->
                selectedIdx = which
            }
            .setPositiveButton("Update") { _, _ ->
                val newDept = departments[selectedIdx]
                authViewModel.updateDepartment(newDept)
                studentViewModel.loadDashboard()
                Toast.makeText(requireContext(), "Department updated to $newDept", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun bindTeamDetails(details: StudentTeamDetails) {
        binding.tvDashboardTeamName.text = details.team.name
        binding.tvDashboardProjectTitle.text = details.project.title

        binding.tvDashboardRoleStatus.text = if (details.isLeader) "Team Leader" else "Team Member"

        val guide = details.project.guideName
        binding.tvDashboardGuideStatus.text = guide ?: "Pending Allocation"
        binding.tvDashboardGuideStatus.setTextColor(
            requireContext().getColor(
                if (guide != null) R.color.secondary_deep_olive else R.color.warning
            )
        )

        binding.tvDashboardProgressStage.text = "Stage 1: Proposal (0%)"
        binding.tvDashboardReviewStatus.text = "Synopsis: Schedule Pending"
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
        fun newInstance() = StudentDashboardFragment()
    }
}
