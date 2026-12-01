package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import coil.transform.CircleCropTransformation
import com.google.android.material.card.MaterialCardView
import com.google.android.material.imageview.ShapeableImageView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentProjectMonitoringBinding
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.ProjectMonitoringDetails
import com.marwadiuniversity.projam.model.TeamMember
import kotlinx.coroutines.launch

class ProjectMonitoringFragment : Fragment() {

    private var _binding: FragmentProjectMonitoringBinding? = null
    private val binding get() = _binding!!

    private val viewModel: FacultyDashboardViewModel by activityViewModels {
        FacultyDashboardViewModel.Factory(requireContext())
    }

    private val githubViewModel: GithubRepoViewModel by viewModels {
        GithubRepoViewModel.Factory(requireContext())
    }

    private var projectId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        projectId = arguments?.getString(ARG_PROJECT_ID).orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProjectMonitoringBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackMonitoring.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        viewModel.loadProjectMonitoringDetails(projectId)

        observeViewModel()
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        val details = state.selectedProjectDetails
                        if (details != null && details.project.projectId == projectId) {
                            renderDetails(details)
                        }
                        state.errorMessage?.let { err ->
                            Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show()
                        }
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

    private fun renderGithubRepo(state: GithubRepoUiState) {
        val repo = state.connectedRepo
        if (repo != null) {
            binding.layoutMonitoringGithubConnected.isVisible = true
            binding.layoutMonitoringGithubUnconnected.isVisible = false
            binding.tvMonitoringGithubBadge.isVisible = true
            binding.tvMonitoringGithubName.text = repo.repoFullName.ifEmpty { "${repo.repoOwner}/${repo.repoName}" }
            binding.tvMonitoringGithubDetails.text = "Branch: ${repo.defaultBranch} • ${if (repo.isPrivate) "Private" else "Public"}"

            binding.btnMonitoringViewGithubActivity.setOnClickListener {
                parentFragmentManager.beginTransaction()
                    .setCustomAnimations(
                        android.R.anim.fade_in,
                        android.R.anim.fade_out,
                        android.R.anim.fade_in,
                        android.R.anim.fade_out
                    )
                    .replace(
                        R.id.fragment_container,
                        RepositoryActivityFragment.newInstance(
                            teamId = repo.teamId,
                            projectId = repo.projectId ?: projectId
                        )
                    )
                    .addToBackStack(null)
                    .commit()
            }
        } else {
            binding.layoutMonitoringGithubConnected.isVisible = false
            binding.layoutMonitoringGithubUnconnected.isVisible = true
            binding.tvMonitoringGithubBadge.isVisible = false
        }
    }

    private fun renderDetails(details: ProjectMonitoringDetails) {
        val project = details.project
        githubViewModel.loadRepository(project.teamId)

        // Top App Bar
        binding.tvMonitoringTitleHeader.text = project.title
        binding.tvMonitoringTeamHeader.text = "${project.teamName} • Monitoring"

        // Section A: Overview
        binding.tvMonitoringTeamName.text = project.teamName
        binding.tvMonitoringStatusBadge.text = project.statusFormatted
        binding.tvMonitoringProjectTitle.text = project.title
        binding.tvMonitoringProjectDesc.text = project.description

        // Leader
        binding.tvMonitoringLeaderName.text = project.leaderName
        binding.tvMonitoringLeaderEmail.text = project.leaderEmail ?: ""
        if (!project.leaderAvatarUrl.isNullOrBlank()) {
            binding.ivMonitoringLeaderAvatar.load(project.leaderAvatarUrl) {
                crossfade(true)
                transformations(CircleCropTransformation())
                placeholder(R.drawable.ic_user_avatar_placeholder)
                error(R.drawable.ic_user_avatar_placeholder)
            }
        } else {
            binding.ivMonitoringLeaderAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
        }

        renderMembersList(project.members)

        // Section B: Kanban Progress
        val todoCount = details.taskCards.count { it.taskStatus == com.marwadiuniversity.projam.model.TaskStatus.TODO }
        val inprogCount = details.taskCards.count { it.taskStatus == com.marwadiuniversity.projam.model.TaskStatus.IN_PROGRESS }
        val compCount = details.taskCards.count { it.taskStatus == com.marwadiuniversity.projam.model.TaskStatus.COMPLETED }
        val totalTasks = details.taskCards.size
        val completionPct = if (totalTasks > 0) (compCount * 100 / totalTasks) else project.completionPercentage

        binding.tvMonitoringCompletionPct.text = "$completionPct%"
        binding.progressMonitoringTask.progress = completionPct
        binding.tvMonitoringTodoCount.text = todoCount.toString()
        binding.tvMonitoringInprogressCount.text = inprogCount.toString()
        binding.tvMonitoringCompletedCount.text = compCount.toString()

        renderTaskCards(details.taskCards, project.teamId)

        // Section C: Meeting Records Shortcut
        val meetingsCount = details.meetingRecords.size
        binding.tvMonitoringMeetingsSummary.text = "$meetingsCount formal review ${if (meetingsCount == 1) "meeting" else "meetings"} recorded with ${project.teamName}."

        val openMeetingsAction = View.OnClickListener {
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
                        teamId = project.teamId,
                        teamName = project.teamName,
                        projectTitle = project.title
                    )
                )
                .addToBackStack(null)
                .commit()
        }

        binding.btnMonitoringTopMeetings.setOnClickListener(openMeetingsAction)
        binding.btnMonitoringManageMeetings.setOnClickListener(openMeetingsAction)

        binding.btnOpenReadonlyKanban.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, KanbanBoardFragment.newInstance(teamId = project.teamId, isFaculty = true))
                .addToBackStack(null)
                .commit()
        }

        binding.btnMonitoringViewDocuments.setOnClickListener {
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
                        teamId = project.teamId,
                        projectId = project.projectId,
                        isTeamLeader = false
                    )
                )
                .addToBackStack(null)
                .commit()
        }
    }

    private fun renderMembersList(members: List<TeamMember>) {
        binding.layoutMonitoringMembersList.removeAllViews()
        val density = resources.displayMetrics.density

        if (members.isEmpty()) {
            val emptyTv = TextView(requireContext()).apply {
                text = "No additional teammates assigned."
                setTextColor(requireContext().getColor(R.color.muted_text))
                textSize = 12f
                setPadding(0, (4f * density).toInt(), 0, (4f * density).toInt())
            }
            binding.layoutMonitoringMembersList.addView(emptyTv)
            return
        }

        members.forEach { member ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                val pV = (6f * density).toInt()
                setPadding(0, pV, 0, pV)
            }

            val avatar = ShapeableImageView(requireContext()).apply {
                layoutParams = ViewGroup.LayoutParams((28f * density).toInt(), (28f * density).toInt())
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

            val nameCol = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                p.marginStart = (10f * density).toInt()
                layoutParams = p
            }

            val nameView = TextView(requireContext()).apply {
                text = member.fullName
                setTextColor(requireContext().getColor(R.color.primary_text))
                textSize = 13f
                setTypeface(null, if (member.isLeader) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            }

            val emailView = TextView(requireContext()).apply {
                text = member.email ?: ""
                setTextColor(requireContext().getColor(R.color.secondary_text))
                textSize = 11f
            }

            nameCol.addView(nameView)
            if (!member.email.isNullOrBlank()) {
                nameCol.addView(emailView)
            }

            val roleBadge = TextView(requireContext()).apply {
                text = if (member.isLeader) "Leader" else "Member"
                setTextColor(if (member.isLeader) requireContext().getColor(R.color.primary_warm_saffron) else requireContext().getColor(R.color.secondary_deep_olive))
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setBackgroundResource(if (member.isLeader) R.drawable.bg_banner_warning else R.drawable.bg_banner_success)
                val h = (8f * density).toInt()
                val v = (2f * density).toInt()
                setPadding(h, v, h, v)
            }

            row.addView(avatar)
            row.addView(nameCol)
            row.addView(roleBadge)
            binding.layoutMonitoringMembersList.addView(row)
        }
    }

    private fun renderTaskCards(tasks: List<KanbanTask>, teamId: String) {
        binding.layoutMonitoringTaskCards.removeAllViews()
        val density = resources.displayMetrics.density

        if (tasks.isEmpty()) {
            val emptyTv = TextView(requireContext()).apply {
                text = "No task cards registered on the Kanban board yet."
                setTextColor(requireContext().getColor(R.color.muted_text))
                textSize = 13f
                setPadding(0, (6f * density).toInt(), 0, (6f * density).toInt())
            }
            binding.layoutMonitoringTaskCards.addView(emptyTv)
            return
        }

        tasks.forEach { task ->
            val card = MaterialCardView(requireContext()).apply {
                radius = 12f * density
                strokeColor = requireContext().getColor(R.color.card_border)
                strokeWidth = (1f * density).toInt()
                setCardBackgroundColor(requireContext().getColor(R.color.page_background))
                elevation = 0f
                isClickable = true
                isFocusable = true
                val lp = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = (8f * density).toInt()
                layoutParams = lp
            }

            val col = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                val p = (12f * density).toInt()
                setPadding(p, p, p, p)
            }

            val titleView = TextView(requireContext()).apply {
                text = task.title
                setTextColor(requireContext().getColor(R.color.primary_text))
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            val metaRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = (6f * density).toInt()
                layoutParams = lp
            }

            val assigneeView = TextView(requireContext()).apply {
                text = task.assigneeName ?: "Unassigned"
                setTextColor(requireContext().getColor(R.color.secondary_text))
                textSize = 12f
                val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                layoutParams = p
            }

            val statusBadge = TextView(requireContext()).apply {
                text = "${task.taskStatus.displayName} ▾"
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                val h = (8f * density).toInt()
                val v = (2f * density).toInt()
                setPadding(h, v, h, v)

                when (task.taskStatus) {
                    com.marwadiuniversity.projam.model.TaskStatus.COMPLETED -> {
                        setBackgroundResource(R.drawable.bg_banner_success)
                        setTextColor(requireContext().getColor(R.color.secondary_deep_olive))
                    }
                    com.marwadiuniversity.projam.model.TaskStatus.IN_PROGRESS -> {
                        setBackgroundResource(R.drawable.bg_banner_warning)
                        setTextColor(requireContext().getColor(R.color.primary_warm_saffron))
                    }
                    else -> {
                        setBackgroundResource(R.drawable.bg_banner_warning)
                        setTextColor(requireContext().getColor(R.color.secondary_text))
                    }
                }
            }

            metaRow.addView(assigneeView)
            metaRow.addView(statusBadge)
            col.addView(titleView)
            col.addView(metaRow)
            card.addView(col)

            card.setOnClickListener {
                showTaskStatusDialog(task, teamId)
            }

            binding.layoutMonitoringTaskCards.addView(card)
        }
    }

    private fun showTaskStatusDialog(task: KanbanTask, teamId: String) {
        val statuses = listOf(
            com.marwadiuniversity.projam.model.TaskStatus.TODO,
            com.marwadiuniversity.projam.model.TaskStatus.IN_PROGRESS,
            com.marwadiuniversity.projam.model.TaskStatus.COMPLETED
        )
        val displayNames = statuses.map { it.displayName }.toTypedArray()

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Update Status: ${task.title}")
            .setItems(displayNames) { _, which ->
                val newStatus = statuses[which]
                lifecycleScope.launch {
                    val prefs = com.marwadiuniversity.projam.data.DevRolePreferences.getInstance(requireContext())
                    val kanbanRepo = com.marwadiuniversity.projam.data.KanbanRepositoryImpl(devRolePreferences = prefs)
                    val result = kanbanRepo.updateTaskStatus(task.id, teamId, newStatus)
                    if (result.isSuccess) {
                        Toast.makeText(requireContext(), "Task moved to ${newStatus.displayName}", Toast.LENGTH_SHORT).show()
                        viewModel.loadProjectMonitoringDetails(projectId)
                    } else {
                        Toast.makeText(requireContext(), "Failed to move task: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_PROJECT_ID = "arg_project_id"

        fun newInstance(projectId: String) = ProjectMonitoringFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_PROJECT_ID, projectId)
            }
        }
    }
}
