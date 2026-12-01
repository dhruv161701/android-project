package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.GithubRepoOption
import com.marwadiuniversity.projam.model.ProjectGithubRepository

data class GithubRepoUiState(
    val isLoading: Boolean = false,
    val isActionLoading: Boolean = false,
    val isTeamLeader: Boolean = false,
    val connectedRepo: ProjectGithubRepository? = null,
    val availableRepos: List<GithubRepoOption> = emptyList(),
    val isSearchingRepos: Boolean = false,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
