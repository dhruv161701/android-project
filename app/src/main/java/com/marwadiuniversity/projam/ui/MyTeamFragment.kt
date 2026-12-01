package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import coil.transform.CircleCropTransformation
import com.google.android.material.card.MaterialCardView
import com.google.android.material.imageview.ShapeableImageView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.GithubOAuthHelper
import com.marwadiuniversity.projam.data.StudentRepositoryImpl
import com.marwadiuniversity.projam.databinding.DialogConnectGithubRepoBinding
import com.marwadiuniversity.projam.databinding.FragmentMyTeamBinding
import com.marwadiuniversity.projam.model.GithubRepoOption
import com.marwadiuniversity.projam.model.GuideRequestStatus
import com.marwadiuniversity.projam.model.ProjectGithubRepository
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.TeamInvitation
import com.marwadiuniversity.projam.model.TeamMember
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

class MyTeamFragment : Fragment() {

    private var _binding: FragmentMyTeamBinding? = null
    private val binding get() = _binding!!

    private val studentViewModel: StudentViewModel by activityViewModels {
        StudentViewModel.Factory(requireContext())
    }

    private val guideViewModel: GuideViewModel by activityViewModels {
        GuideViewModel.Factory(requireContext())
    }

    private val githubViewModel: GithubRepoViewModel by viewModels {
        GithubRepoViewModel.Factory(requireContext())
    }

    private var currentTeamDetails: StudentTeamDetails? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMyTeamBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackMyTeam.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnCreateTeamFromMyTeam.setOnClickListener {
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

        binding.btnInviteMembers.setOnClickListener {
            val team = currentTeamDetails?.team
            if (team != null) {
                parentFragmentManager.beginTransaction()
                    .setCustomAnimations(
                        android.R.anim.fade_in,
                        android.R.anim.fade_out,
                        android.R.anim.fade_in,
                        android.R.anim.fade_out
                    )
                    .replace(R.id.fragment_container, InviteMembersFragment.newInstance(team.id))
                    .addToBackStack(null)
                    .commit()
            }
        }

        binding.btnOpenChatMyTeam.setOnClickListener {
            val team = currentTeamDetails?.team ?: return@setOnClickListener
            val memberCount = currentTeamDetails?.members?.size ?: 1
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(
                    R.id.fragment_container,
                    ChatConversationFragment.newInstance(
                        teamId = team.id,
                        teamName = team.name,
                        memberCount = memberCount
                    )
                )
                .addToBackStack(null)
                .commit()
        }

        binding.btnOpenKanbanMyTeam.setOnClickListener {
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

        binding.btnOpenMeetingsMyTeam.setOnClickListener {
            val details = currentTeamDetails ?: return@setOnClickListener
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(
                    R.id.fragment_container,
                    MeetingRecordsFragment.newInstance(
                        teamId = details.team.id,
                        teamName = details.team.name,
                        projectTitle = details.project.title
                    )
                )
                .addToBackStack(null)
                .commit()
        }

        val openDocumentsAction = View.OnClickListener {
            val details = currentTeamDetails ?: return@OnClickListener
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(
                    R.id.fragment_container,
                    ProjectDocumentsFragment.newInstance(
                        teamId = details.team.id,
                        projectId = details.project?.id,
                        isTeamLeader = details.isLeader
                    )
                )
                .addToBackStack(null)
                .commit()
        }
        binding.btnOpenDocumentsMyTeam.setOnClickListener(openDocumentsAction)
        binding.btnCardOpenDocuments.setOnClickListener(openDocumentsAction)

        val openDeliverablesAction = View.OnClickListener {
            val details = currentTeamDetails ?: return@OnClickListener
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(
                    R.id.fragment_container,
                    TeamDeliverablesFragment.newInstance(
                        teamId = details.team.id,
                        projectId = details.project?.id,
                        isTeamLeader = details.isLeader
                    )
                )
                .addToBackStack(null)
                .commit()
        }
        binding.btnOpenDeliverablesMyTeam.setOnClickListener(openDeliverablesAction)
        binding.btnCardOpenDeliverables.setOnClickListener(openDeliverablesAction)

        binding.btnLeaveTeam.setOnClickListener {
            val details = currentTeamDetails ?: return@setOnClickListener
            confirmLeaveTeam(details)
        }

        binding.btnFindGuideMyTeam.setOnClickListener {
            val team = currentTeamDetails?.team ?: return@setOnClickListener
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, FindGuideFragment.newInstance(team.id))
                .addToBackStack(null)
                .commit()
        }

        binding.btnCancelGuideRequestMyTeam.setOnClickListener {
            val pendingRequest = guideViewModel.uiState.value.teamGuideStatus?.activeRequest
            val facultyName = pendingRequest?.facultyName ?: "the faculty member"
            AlertDialog.Builder(requireContext())
                .setTitle("Cancel Guide Request")
                .setMessage("Are you sure you want to cancel the pending guide request to $facultyName?")
                .setPositiveButton("Cancel Request") { _, _ ->
                    guideViewModel.cancelPendingRequest()
                }
                .setNegativeButton("Keep Request", null)
                .show()
        }

        binding.btnConnectGithubRepo.setOnClickListener {
            val team = currentTeamDetails?.team ?: return@setOnClickListener
            val project = currentTeamDetails?.project
            showConnectGithubDialog(team.id, project?.id)
        }

        binding.btnGithubViewActivity.setOnClickListener {
            val team = currentTeamDetails?.team ?: return@setOnClickListener
            val project = currentTeamDetails?.project
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, RepositoryActivityFragment.newInstance(team.id, project?.id))
                .addToBackStack(null)
                .commit()
        }

        binding.btnGithubDisconnect.setOnClickListener {
            val team = currentTeamDetails?.team ?: return@setOnClickListener
            val repoName = githubViewModel.uiState.value.connectedRepo?.repoName ?: "this repository"
            AlertDialog.Builder(requireContext())
                .setTitle("Disconnect Repository")
                .setMessage("Are you sure you want to disconnect $repoName from your team project?")
                .setPositiveButton("Disconnect") { _, _ ->
                    githubViewModel.disconnectRepository(team.id)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    studentViewModel.dashboardState.collect { state ->
                        when (state) {
                            is StudentDashboardUiState.HasTeam -> {
                                binding.layoutMyTeamContent.isVisible = true
                                binding.layoutMyTeamEmpty.isVisible = false
                                currentTeamDetails = state.teamDetails
                                bindTeamDetails(state.teamDetails)
                            }
                            is StudentDashboardUiState.NoTeam -> {
                                binding.layoutMyTeamContent.isVisible = false
                                binding.layoutMyTeamEmpty.isVisible = true
                                currentTeamDetails = null
                            }
                            is StudentDashboardUiState.Loading,
                            is StudentDashboardUiState.Error -> {
                                // Keep views hidden while loading or error
                            }
                        }
                    }
                }

                launch {
                    studentViewModel.memberActionState.collect { state ->
                        when (state) {
                            is MemberActionUiState.Idle -> {}
                            is MemberActionUiState.Loading -> {}
                            is MemberActionUiState.Success -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                                studentViewModel.resetMemberActionState()
                            }
                            is MemberActionUiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                studentViewModel.resetMemberActionState()
                            }
                        }
                    }
                }

                launch {
                    guideViewModel.uiState.collect { state ->
                        renderGuideStatus(state)
                    }
                }

                launch {
                    githubViewModel.uiState.collect { state ->
                        renderGithubRepo(state)
                    }
                }
            }
        }
    }

    private fun bindTeamDetails(details: StudentTeamDetails) {
        binding.tvTeamName.text = details.team.name
        binding.tvProjectStatusBadge.text = details.project.statusFormatted
        binding.tvTeamCreatedDate.text = formatFormedDate(details.team.createdAt)

        binding.tvProjectTitle.text = details.project.title
        binding.tvProjectDesc.text = details.project.description

        val guide = details.project.guideName
        binding.tvProjectGuide.text = guide ?: "Pending Allocation"
        binding.tvProjectGuide.setTextColor(
            requireContext().getColor(
                if (guide != null) R.color.secondary_deep_olive else R.color.warning
            )
        )

        // Invite button visible only for leader
        binding.btnInviteMembers.isVisible = details.isLeader

        // Leave team visible only for non-leader members
        binding.btnLeaveTeam.isVisible = !details.isLeader

        guideViewModel.loadGuideDiscovery(details.team.id)
        githubViewModel.loadRepository(details.team.id, knownIsLeader = details.isLeader)

        bindMembersList(details)
        bindSentInvitations(details)
    }

    private fun renderGithubRepo(state: GithubRepoUiState) {
        state.actionSuccessMessage?.let {
            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
            githubViewModel.clearMessages()
        }
        state.errorMessage?.let {
            Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
            githubViewModel.clearMessages()
        }

        val repo = state.connectedRepo
        if (repo != null) {
            binding.layoutGithubConnected.isVisible = true
            binding.layoutGithubUnconnected.isVisible = false
            binding.tvGithubRepoBadge.isVisible = true
            binding.tvGithubRepoName.text = repo.repoFullName.ifEmpty { "${repo.repoOwner}/${repo.repoName}" }
            binding.tvGithubRepoDetails.text = "Branch: ${repo.defaultBranch} • ${if (repo.isPrivate) "Private" else "Public"}"
            binding.btnGithubDisconnect.isVisible = state.isTeamLeader
        } else {
            binding.layoutGithubConnected.isVisible = false
            binding.layoutGithubUnconnected.isVisible = true
            binding.tvGithubRepoBadge.isVisible = false
            binding.btnConnectGithubRepo.isVisible = state.isTeamLeader
            if (!state.isTeamLeader) {
                binding.tvGithubUnconnectedHint.text = "No repository connected yet. Only the team leader can link a GitHub repository."
            } else {
                binding.tvGithubUnconnectedHint.text = "No repository connected. Link your team repository to monitor commits and PRs."
            }
        }
    }

    private fun showConnectGithubDialog(teamId: String, projectId: String?) {
        val dialogBinding = DialogConnectGithubRepoBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        var selectedRepoOption: GithubRepoOption? = null
        val optionsAdapter = GithubRepoOptionsAdapter { option ->
            selectedRepoOption = option
            dialogBinding.tvDialogError.isVisible = false
        }
        dialogBinding.rvAvailableRepos.layoutManager = LinearLayoutManager(requireContext())
        dialogBinding.rvAvailableRepos.adapter = optionsAdapter

        val devPrefs = DevRolePreferences.getInstance(requireContext())
        val hasToken = !devPrefs.getGithubAccessToken().isNullOrBlank()
        if (hasToken) {
            dialogBinding.btnGithubOauthLogin.text = "Connected with GitHub (Click to Switch Account)"
            dialogBinding.tvGithubAuthStatus.isVisible = true
            dialogBinding.tvGithubAuthStatus.text = "✓ GitHub account authorized"
        } else {
            dialogBinding.btnGithubOauthLogin.text = "Sign in with GitHub Account"
            dialogBinding.tvGithubAuthStatus.isVisible = false
        }

        dialogBinding.btnGithubOauthLogin.setOnClickListener {
            GithubOAuthHelper.launchOAuthAuthorization(requireContext())
            dialog.dismiss()
        }

        // Fetch available repos
        githubViewModel.searchRepositories()

        viewLifecycleOwner.lifecycleScope.launch {
            githubViewModel.uiState.collect { state ->
                dialogBinding.progressSearchRepos.isVisible = state.isSearchingRepos
                optionsAdapter.submitList(state.availableRepos)
                if (selectedRepoOption == null && state.availableRepos.isNotEmpty()) {
                    selectedRepoOption = state.availableRepos.first()
                    optionsAdapter.setSelectedId(selectedRepoOption?.id)
                }
            }
        }

        dialogBinding.etSearchRepos.doAfterTextChanged { text ->
            githubViewModel.searchRepositories(text?.toString())
        }

        dialogBinding.toggleRepoMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            if (checkedId == R.id.btn_mode_select) {
                dialogBinding.layoutModeSelect.isVisible = true
                dialogBinding.layoutModeManual.isVisible = false
            } else {
                dialogBinding.layoutModeSelect.isVisible = false
                dialogBinding.layoutModeManual.isVisible = true
            }
        }

        dialogBinding.btnDialogCancel.setOnClickListener {
            dialog.dismiss()
        }

        dialogBinding.btnDialogConnect.setOnClickListener {
            if (dialogBinding.layoutModeSelect.isVisible) {
                val chosen = selectedRepoOption
                if (chosen == null) {
                    dialogBinding.tvDialogError.isVisible = true
                    dialogBinding.tvDialogError.text = "Please select a repository from the list."
                    return@setOnClickListener
                }
                githubViewModel.linkRepository(teamId, projectId, chosen)
                dialog.dismiss()
            } else {
                val owner = dialogBinding.etRepoOwner.text?.toString()?.trim().orEmpty()
                val name = dialogBinding.etRepoName.text?.toString()?.trim().orEmpty()
                val url = dialogBinding.etRepoUrl.text?.toString()?.trim().orEmpty()
                val branch = dialogBinding.etDefaultBranch.text?.toString()?.trim().orEmpty()
                val isPrivate = dialogBinding.cbIsPrivate.isChecked

                if (owner.isEmpty() || name.isEmpty() || url.isEmpty()) {
                    dialogBinding.tvDialogError.isVisible = true
                    dialogBinding.tvDialogError.text = "Please fill in repository owner, name, and URL."
                    return@setOnClickListener
                }
                githubViewModel.linkCustomRepository(
                    teamId = teamId,
                    projectId = projectId,
                    owner = owner,
                    name = name,
                    url = url,
                    branch = branch.ifEmpty { "main" },
                    isPrivate = isPrivate
                )
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun renderGuideStatus(state: GuideUiState) {
        state.actionSuccessMessage?.let { msg ->
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
            guideViewModel.clearMessages()
        }
        state.errorMessage?.let { err ->
            Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
            guideViewModel.clearMessages()
        }

        val status = state.teamGuideStatus
        val assignedGuide = status?.assignedGuide
        val activeRequest = status?.activeRequest
        val projectGuide = currentTeamDetails?.project?.guideName

        when {
            assignedGuide != null -> {
                binding.tvProjectGuide.text = assignedGuide.fullName
                binding.tvProjectGuide.setTextColor(requireContext().getColor(R.color.secondary_deep_olive))
                binding.tvGuideStatusDetail.isVisible = false
                binding.btnFindGuideMyTeam.isVisible = false
                binding.btnCancelGuideRequestMyTeam.isVisible = false
            }
            !projectGuide.isNullOrBlank() -> {
                binding.tvProjectGuide.text = projectGuide
                binding.tvProjectGuide.setTextColor(requireContext().getColor(R.color.secondary_deep_olive))
                binding.tvGuideStatusDetail.isVisible = false
                binding.btnFindGuideMyTeam.isVisible = false
                binding.btnCancelGuideRequestMyTeam.isVisible = false
            }
            status?.hasPendingRequest == true -> {
                binding.tvProjectGuide.text = "Request Pending"
                binding.tvProjectGuide.setTextColor(requireContext().getColor(R.color.warning))
                binding.tvGuideStatusDetail.isVisible = true
                binding.tvGuideStatusDetail.text = "Pending request to ${activeRequest?.facultyName ?: "Faculty"}"
                binding.btnFindGuideMyTeam.isVisible = false
                binding.btnCancelGuideRequestMyTeam.isVisible = currentTeamDetails?.isLeader == true
            }
            else -> {
                binding.tvProjectGuide.text = "Pending Allocation"
                binding.tvProjectGuide.setTextColor(requireContext().getColor(R.color.warning))
                binding.btnFindGuideMyTeam.isVisible = currentTeamDetails?.isLeader == true
                binding.btnCancelGuideRequestMyTeam.isVisible = false
                if (activeRequest != null && activeRequest.status == GuideRequestStatus.REJECTED) {
                    binding.tvGuideStatusDetail.isVisible = true
                    val remarks = activeRequest.rejectionRemarks
                    binding.tvGuideStatusDetail.text = "Previous request rejected${if (!remarks.isNullOrBlank()) ": $remarks" else ""}"
                } else {
                    binding.tvGuideStatusDetail.isVisible = false
                }
            }
        }
    }

    private fun bindMembersList(details: StudentTeamDetails) {
        val members = details.members
        binding.tvMembersCountHeader.text = "Team Members (${members.size})"

        val leader = members.firstOrNull { it.isLeader } ?: members.firstOrNull()

        if (leader != null) {
            binding.tvLeaderName.text = leader.fullName
            binding.tvLeaderEmail.text = leader.email ?: ""
            if (!leader.avatarUrl.isNullOrBlank()) {
                binding.ivLeaderAvatar.load(leader.avatarUrl) {
                    crossfade(true)
                    transformations(CircleCropTransformation())
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                }
            } else {
                binding.ivLeaderAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }
        }

        // Additional members beyond the leader
        val otherMembers = members.filter { it.userId != leader?.userId }
        // Keep only the first child (the leader card layout)
        if (binding.layoutMembersList.childCount > 1) {
            binding.layoutMembersList.removeViews(1, binding.layoutMembersList.childCount - 1)
        }

        val density = resources.displayMetrics.density

        otherMembers.forEach { member ->
            val cardView = MaterialCardView(requireContext()).apply {
                radius = 14f * density
                strokeColor = requireContext().getColor(R.color.card_border)
                strokeWidth = (1f * density).toInt()
                setCardBackgroundColor(requireContext().getColor(R.color.card_surface))
                elevation = 0f
                val params = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                params.topMargin = (12f * density).toInt()
                layoutParams = params
            }

            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                val padH = (16f * density).toInt()
                val padV = (14f * density).toInt()
                setPadding(padH, padV, padH, padV)
            }

            val avatarSize = (44f * density).toInt()
            val avatar = ShapeableImageView(requireContext()).apply {
                layoutParams = ViewGroup.LayoutParams(avatarSize, avatarSize)
                if (!member.avatarUrl.isNullOrBlank()) {
                    load(member.avatarUrl) {
                        crossfade(true)
                        transformations(CircleCropTransformation())
                        placeholder(R.drawable.ic_user_avatar_placeholder)
                        error(R.drawable.ic_user_avatar_placeholder)
                    }
                } else {
                    setImageResource(R.drawable.ic_user_avatar_placeholder)
                }
            }

            val infoCol = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                p.marginStart = (14f * density).toInt()
                layoutParams = p
            }

            val nameView = TextView(requireContext()).apply {
                text = member.fullName
                setTextColor(requireContext().getColor(R.color.primary_text))
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            val emailView = TextView(requireContext()).apply {
                text = member.email ?: ""
                setTextColor(requireContext().getColor(R.color.secondary_text))
                textSize = 12f
            }

            infoCol.addView(nameView)
            infoCol.addView(emailView)

            val roleBadge = TextView(requireContext()).apply {
                text = "Member"
                setTextColor(requireContext().getColor(R.color.secondary_deep_olive))
                textSize = 11f
                setBackgroundResource(R.drawable.bg_banner_success)
                val h = (10f * density).toInt()
                val v = (4f * density).toInt()
                setPadding(h, v, h, v)
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            row.addView(avatar)
            row.addView(infoCol)
            row.addView(roleBadge)

            // Remove member button (only visible to team leader)
            if (details.isLeader) {
                val btnRemove = ImageButton(requireContext()).apply {
                    layoutParams = ViewGroup.LayoutParams((36f * density).toInt(), (36f * density).toInt())
                    setBackgroundResource(android.R.color.transparent)
                    setImageResource(R.drawable.ic_remove_member)
                    contentDescription = "Remove Member"
                    setOnClickListener {
                        confirmRemoveMember(details.team.id, member)
                    }
                }
                row.addView(btnRemove)
            }

            cardView.addView(row)
            binding.layoutMembersList.addView(cardView)
        }
    }

    private fun bindSentInvitations(details: StudentTeamDetails) {
        if (!details.isLeader) {
            binding.layoutSentInvitationsSection.isVisible = false
            return
        }

        binding.layoutSentInvitationsSection.isVisible = true
        binding.layoutSentInvitationsList.removeAllViews()

        viewLifecycleOwner.lifecycleScope.launch {
            val repository = StudentRepositoryImpl.getInstance(requireContext())
            val result = repository.getTeamSentInvitations(details.team.id)
            val invitations = result.getOrNull().orEmpty()

            if (!isAdded) return@launch

            if (invitations.isEmpty()) {
                val emptyTv = TextView(requireContext()).apply {
                    text = "No pending or sent invitations."
                    setTextColor(requireContext().getColor(R.color.muted_text))
                    textSize = 13f
                    val density = resources.displayMetrics.density
                    setPadding(0, (4f * density).toInt(), 0, (8f * density).toInt())
                }
                binding.layoutSentInvitationsList.addView(emptyTv)
            } else {
                renderSentInvitationsList(invitations)
            }
        }
    }

    private fun renderSentInvitationsList(invitations: List<TeamInvitation>) {
        val density = resources.displayMetrics.density
        binding.layoutSentInvitationsList.removeAllViews()

        invitations.forEach { inv ->
            val card = MaterialCardView(requireContext()).apply {
                radius = 12f * density
                strokeColor = requireContext().getColor(R.color.card_border)
                strokeWidth = (1f * density).toInt()
                setCardBackgroundColor(requireContext().getColor(R.color.card_surface))
                elevation = 0f
                val params = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin = (8f * density).toInt()
                layoutParams = params
            }

            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                val p = (14f * density).toInt()
                setPadding(p, p, p, p)
            }

            val infoCol = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                layoutParams = lp
            }

            val nameView = TextView(requireContext()).apply {
                text = inv.recipientName ?: inv.recipientEmail ?: "Student"
                setTextColor(requireContext().getColor(R.color.primary_text))
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            val emailView = TextView(requireContext()).apply {
                text = inv.recipientEmail ?: ""
                setTextColor(requireContext().getColor(R.color.secondary_text))
                textSize = 11f
            }

            infoCol.addView(nameView)
            infoCol.addView(emailView)

            val statusBadge = TextView(requireContext()).apply {
                text = inv.statusFormatted
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                val h = (8f * density).toInt()
                val v = (3f * density).toInt()
                setPadding(h, v, h, v)

                when (inv.status.lowercase()) {
                    "accepted" -> {
                        setBackgroundResource(R.drawable.bg_banner_success)
                        setTextColor(requireContext().getColor(R.color.secondary_deep_olive))
                    }
                    "rejected" -> {
                        setBackgroundResource(R.drawable.bg_banner_error)
                        setTextColor(requireContext().getColor(R.color.error))
                    }
                    else -> {
                        setBackgroundResource(R.drawable.bg_banner_warning)
                        setTextColor(requireContext().getColor(R.color.primary_warm_saffron))
                    }
                }
            }

            row.addView(infoCol)
            row.addView(statusBadge)
            card.addView(row)
            binding.layoutSentInvitationsList.addView(card)
        }
    }

    private fun confirmRemoveMember(teamId: String, member: TeamMember) {
        AlertDialog.Builder(requireContext())
            .setTitle("Remove Member")
            .setMessage("Are you sure you want to remove ${member.fullName} from the team? They will lose access to team projects.")
            .setPositiveButton("Remove") { _, _ ->
                studentViewModel.removeMember(teamId, member)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmLeaveTeam(details: StudentTeamDetails) {
        if (details.isLeader) {
            AlertDialog.Builder(requireContext())
                .setTitle("Leader Departure Restricted")
                .setMessage("As the team leader, you cannot leave the team without transferring leadership or completing a formal closure.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Leave Team")
            .setMessage("Are you sure you want to leave \"${details.team.name}\"? You will no longer be an active member of this project team.")
            .setPositiveButton("Leave Team") { _, _ ->
                studentViewModel.leaveTeam(details.team.id)
                parentFragmentManager.popBackStack()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun formatFormedDate(isoString: String?): String {
        if (isoString.isNullOrBlank()) return "Formed recently"
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(isoString.take(10))
            val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.US)
            if (date != null) "Formed on ${formatter.format(date)}" else "Formed on ${isoString.take(10)}"
        } catch (_: Exception) {
            "Formed on ${isoString.take(10)}"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = MyTeamFragment()
    }
}
