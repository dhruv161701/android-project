package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.GithubActivityData
import com.marwadiuniversity.projam.model.GithubRepoOption
import com.marwadiuniversity.projam.model.ProjectGithubRepository
import kotlinx.coroutines.flow.Flow

interface GithubRepository {
    fun observeRepository(teamId: String): Flow<ProjectGithubRepository?>
    suspend fun getConnectedRepository(teamId: String): Result<ProjectGithubRepository?>
    suspend fun getUserRepositories(query: String? = null): Result<List<GithubRepoOption>>
    suspend fun linkRepository(
        teamId: String,
        projectId: String?,
        repoOwner: String,
        repoName: String,
        repoUrl: String,
        description: String? = null,
        defaultBranch: String = "main",
        isPrivate: Boolean = false
    ): Result<ProjectGithubRepository>
    suspend fun disconnectRepository(teamId: String): Result<Unit>
    suspend fun getRepositoryActivity(teamId: String, forceRefresh: Boolean = false): Result<GithubActivityData>
    suspend fun isCurrentUserTeamLeader(teamId: String): Boolean
}
