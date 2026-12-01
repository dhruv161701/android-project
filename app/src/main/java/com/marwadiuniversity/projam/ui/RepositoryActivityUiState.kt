package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.GithubActivityData
import com.marwadiuniversity.projam.model.ProjectGithubRepository

enum class RepositoryActivityTab {
    COMMITS,
    PULL_REQUESTS,
    BRANCHES
}

data class RepositoryActivityUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val repository: ProjectGithubRepository? = null,
    val activity: GithubActivityData = GithubActivityData(),
    val selectedTab: RepositoryActivityTab = RepositoryActivityTab.COMMITS,
    val errorMessage: String? = null,
    val actionSuccessMessage: String? = null
)
