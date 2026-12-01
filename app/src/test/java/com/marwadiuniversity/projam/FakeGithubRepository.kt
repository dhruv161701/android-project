package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.GithubRepository
import com.marwadiuniversity.projam.model.GithubActivityData
import com.marwadiuniversity.projam.model.GithubBranchItem
import com.marwadiuniversity.projam.model.GithubCommitItem
import com.marwadiuniversity.projam.model.GithubPullRequestItem
import com.marwadiuniversity.projam.model.GithubRepoOption
import com.marwadiuniversity.projam.model.ProjectGithubRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class FakeGithubRepository : GithubRepository {

    val repositories = mutableMapOf<String, ProjectGithubRepository>()
    val activities = mutableMapOf<String, GithubActivityData>()
    var shouldFail: Boolean = false
    var failureMessage: String = "Simulated network failure"
    var isLeaderOverride: Boolean = true

    private val _repoFlow = MutableStateFlow<ProjectGithubRepository?>(null)

    val sampleRepoOptions = listOf(
        GithubRepoOption(
            id = 101L,
            name = "projam-mobile",
            fullName = "student-lead/projam-mobile",
            owner = "student-lead",
            htmlUrl = "https://github.com/student-lead/projam-mobile",
            description = "Native Android capstone project management application",
            defaultBranch = "main",
            isPrivate = false
        ),
        GithubRepoOption(
            id = 102L,
            name = "smart-campus-backend",
            fullName = "student-lead/smart-campus-backend",
            owner = "student-lead",
            htmlUrl = "https://github.com/student-lead/smart-campus-backend",
            description = "FastAPI backend services for campus navigation and attendance",
            defaultBranch = "main",
            isPrivate = true
        )
    )

    override fun observeRepository(teamId: String): Flow<ProjectGithubRepository?> {
        _repoFlow.value = repositories[teamId]
        return _repoFlow.asStateFlow()
    }

    override suspend fun getConnectedRepository(teamId: String): Result<ProjectGithubRepository?> {
        if (shouldFail) return Result.failure(RuntimeException(failureMessage))
        return Result.success(repositories[teamId])
    }

    override suspend fun getUserRepositories(query: String?): Result<List<GithubRepoOption>> {
        if (shouldFail) return Result.failure(RuntimeException(failureMessage))
        val filtered = if (query.isNullOrBlank()) {
            sampleRepoOptions
        } else {
            val q = query.lowercase()
            sampleRepoOptions.filter {
                it.name.lowercase().contains(q) || it.fullName.lowercase().contains(q)
            }
        }
        return Result.success(filtered)
    }

    override suspend fun linkRepository(
        teamId: String,
        projectId: String?,
        repoOwner: String,
        repoName: String,
        repoUrl: String,
        description: String?,
        defaultBranch: String,
        isPrivate: Boolean
    ): Result<ProjectGithubRepository> {
        if (shouldFail) return Result.failure(RuntimeException(failureMessage))
        val repo = ProjectGithubRepository(
            id = UUID.randomUUID().toString(),
            teamId = teamId,
            projectId = projectId,
            repoName = repoName,
            repoOwner = repoOwner,
            repoFullName = "$repoOwner/$repoName",
            repoUrl = repoUrl,
            description = description,
            defaultBranch = defaultBranch,
            isPrivate = isPrivate,
            status = "CONNECTED",
            connectedBy = "test_user_id",
            connectedAt = "2026-11-18T10:00:00Z"
        )
        repositories[teamId] = repo
        _repoFlow.value = repo

        // Seed activity
        activities[teamId] = GithubActivityData(
            commits = listOf(
                GithubCommitItem("c1", "feat: initial commit", "Dev Lead", "1 hour ago", "$repoUrl/commit/c1"),
                GithubCommitItem("c2", "fix: layout update", "Member 1", "2 hours ago", "$repoUrl/commit/c2")
            ),
            pullRequests = listOf(
                GithubPullRequestItem(1, "feat: implement integration", "Dev Lead", "open", "Yesterday", null, "$repoUrl/pull/1")
            ),
            branches = listOf(
                GithubBranchItem("main", true, "c1"),
                GithubBranchItem("feature/branch", false, "c2")
            ),
            lastFetchedAt = "2026-11-18T10:00:00Z"
        )

        return Result.success(repo)
    }

    override suspend fun disconnectRepository(teamId: String): Result<Unit> {
        if (shouldFail) return Result.failure(RuntimeException(failureMessage))
        repositories.remove(teamId)
        activities.remove(teamId)
        _repoFlow.value = null
        return Result.success(Unit)
    }

    override suspend fun getRepositoryActivity(
        teamId: String,
        forceRefresh: Boolean
    ): Result<GithubActivityData> {
        if (shouldFail) return Result.failure(RuntimeException(failureMessage))
        val activity = activities[teamId] ?: GithubActivityData()
        return Result.success(activity)
    }

    override suspend fun isCurrentUserTeamLeader(teamId: String): Boolean {
        return isLeaderOverride
    }
}
