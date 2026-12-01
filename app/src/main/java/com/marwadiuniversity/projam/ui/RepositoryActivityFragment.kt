package com.marwadiuniversity.projam.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentRepositoryActivityBinding
import com.marwadiuniversity.projam.model.ProjectGithubRepository
import kotlinx.coroutines.launch

class RepositoryActivityFragment : Fragment() {

    private var _binding: FragmentRepositoryActivityBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RepositoryActivityViewModel by viewModels {
        RepositoryActivityViewModel.Factory(requireContext())
    }

    private var teamId: String = ""
    private var projectId: String? = null

    private lateinit var commitsAdapter: GithubCommitsAdapter
    private lateinit var prsAdapter: GithubPullRequestsAdapter
    private lateinit var branchesAdapter: GithubBranchesAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        teamId = arguments?.getString(ARG_TEAM_ID) ?: ""
        projectId = arguments?.getString(ARG_PROJECT_ID)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRepositoryActivityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupAdapters()
        setupTabs()
        observeUiState()

        if (teamId.isNotEmpty()) {
            viewModel.loadActivity(teamId)
        }
    }

    private fun setupToolbar() {
        binding.toolbarRepoActivity.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnRefreshActivity.setOnClickListener {
            if (teamId.isNotEmpty()) {
                viewModel.loadActivity(teamId, forceRefresh = true)
            }
        }
    }

    private fun setupAdapters() {
        commitsAdapter = GithubCommitsAdapter { commit ->
            if (commit.url.isNotBlank()) {
                openUrlInBrowser(commit.url)
            }
        }
        prsAdapter = GithubPullRequestsAdapter { pr ->
            if (pr.url.isNotBlank()) {
                openUrlInBrowser(pr.url)
            }
        }
        branchesAdapter = GithubBranchesAdapter {
            // No-op or notification
        }

        binding.rvActivityItems.layoutManager = LinearLayoutManager(requireContext())
        binding.rvActivityItems.adapter = commitsAdapter
    }

    private fun setupTabs() {
        binding.toggleActivityTab.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            when (checkedId) {
                R.id.tab_commits -> viewModel.selectTab(RepositoryActivityTab.COMMITS)
                R.id.tab_pull_requests -> viewModel.selectTab(RepositoryActivityTab.PULL_REQUESTS)
                R.id.tab_branches -> viewModel.selectTab(RepositoryActivityTab.BRANCHES)
            }
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderUi(state)
                }
            }
        }
    }

    private fun renderUi(state: RepositoryActivityUiState) {
        binding.progressActivity.visibility = if (state.isLoading) View.VISIBLE else View.GONE

        // Render Repository Header
        state.repository?.let { repo ->
            bindRepositoryHeader(repo)
        }

        // Update tab titles with counts
        binding.tabCommits.text = "Commits (${state.activity.commits.size})"
        binding.tabPullRequests.text = "PRs (${state.activity.pullRequests.size})"
        binding.tabBranches.text = "Branches (${state.activity.branches.size})"

        // Switch active list based on selected tab
        when (state.selectedTab) {
            RepositoryActivityTab.COMMITS -> {
                binding.rvActivityItems.adapter = commitsAdapter
                commitsAdapter.submitList(state.activity.commits)
                showEmptyStateIfNeeded(
                    isEmpty = state.activity.commits.isEmpty() && !state.isLoading,
                    iconRes = R.drawable.ic_git_commit,
                    title = "No Commits Found",
                    message = "No commit records have been synced for this repository."
                )
            }
            RepositoryActivityTab.PULL_REQUESTS -> {
                binding.rvActivityItems.adapter = prsAdapter
                prsAdapter.submitList(state.activity.pullRequests)
                showEmptyStateIfNeeded(
                    isEmpty = state.activity.pullRequests.isEmpty() && !state.isLoading,
                    iconRes = R.drawable.ic_git_pull_request,
                    title = "No Pull Requests Found",
                    message = "No pull requests have been recorded for this repository."
                )
            }
            RepositoryActivityTab.BRANCHES -> {
                binding.rvActivityItems.adapter = branchesAdapter
                branchesAdapter.submitList(state.activity.branches)
                showEmptyStateIfNeeded(
                    isEmpty = state.activity.branches.isEmpty() && !state.isLoading,
                    iconRes = R.drawable.ic_git_branch,
                    title = "No Branches Found",
                    message = "No branch information is currently available."
                )
            }
        }

        state.actionSuccessMessage?.let {
            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessages()
        }

        state.errorMessage?.let {
            Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
            viewModel.clearMessages()
        }
    }

    private fun bindRepositoryHeader(repo: ProjectGithubRepository) {
        binding.tvRepoFullName.text = repo.repoFullName.ifEmpty { "${repo.repoOwner}/${repo.repoName}" }
        binding.tvRepoVisibility.text = if (repo.isPrivate) "Private" else "Public"
        binding.tvRepoDesc.text = repo.description ?: "No description provided."
        binding.tvRepoBranch.text = repo.defaultBranch

        binding.btnOpenGithub.setOnClickListener {
            val url = repo.repoUrl.ifEmpty { "https://github.com/${repo.repoFullName}" }
            openUrlInBrowser(url)
        }
    }

    private fun showEmptyStateIfNeeded(
        isEmpty: Boolean,
        iconRes: Int,
        title: String,
        message: String
    ) {
        if (isEmpty) {
            binding.layoutEmptyActivity.visibility = View.VISIBLE
            binding.rvActivityItems.visibility = View.GONE
            binding.ivEmptyIcon.setImageResource(iconRes)
            binding.tvEmptyTitle.text = title
            binding.tvEmptyMessage.text = message
        } else {
            binding.layoutEmptyActivity.visibility = View.GONE
            binding.rvActivityItems.visibility = View.VISIBLE
        }
    }

    private fun openUrlInBrowser(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Cannot open URL: $url", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_TEAM_ID = "arg_team_id"
        private const val ARG_PROJECT_ID = "arg_project_id"

        fun newInstance(teamId: String, projectId: String? = null): RepositoryActivityFragment {
            return RepositoryActivityFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TEAM_ID, teamId)
                    putString(ARG_PROJECT_ID, projectId)
                }
            }
        }
    }
}
