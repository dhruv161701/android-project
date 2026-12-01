package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.GithubRepository
import com.marwadiuniversity.projam.data.GithubRepositoryImpl
import com.marwadiuniversity.projam.model.GithubRepoOption
import com.marwadiuniversity.projam.model.ProjectGithubRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GithubRepoViewModel(
    private val repository: GithubRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(GithubRepoUiState())
    val uiState: StateFlow<GithubRepoUiState> = _uiState.asStateFlow()

    fun loadRepository(teamId: String, silent: Boolean = false, knownIsLeader: Boolean? = null) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val isLeader = knownIsLeader ?: repository.isCurrentUserTeamLeader(teamId)
            val repoResult = repository.getConnectedRepository(teamId)

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isTeamLeader = isLeader,
                    connectedRepo = repoResult.getOrNull(),
                    errorMessage = if (repoResult.isFailure && !silent) {
                        repoResult.exceptionOrNull()?.message ?: "Failed to load repository details"
                    } else current.errorMessage
                )
            }
        }
    }

    fun searchRepositories(query: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingRepos = true) }
            val result = repository.getUserRepositories(query)
            _uiState.update { current ->
                current.copy(
                    isSearchingRepos = false,
                    availableRepos = result.getOrDefault(emptyList())
                )
            }
        }
    }

    fun linkRepository(
        teamId: String,
        projectId: String?,
        repoOption: GithubRepoOption
    ) {
        viewModelScope.launch {
            val isLeader = _uiState.value.isTeamLeader || repository.isCurrentUserTeamLeader(teamId)
            if (!isLeader) {
                _uiState.update { it.copy(errorMessage = "Access denied: Only the team leader can connect a GitHub repository.") }
                return@launch
            }
            _uiState.update { it.copy(isTeamLeader = true, isActionLoading = true, errorMessage = null) }
            val result = repository.linkRepository(
                teamId = teamId,
                projectId = projectId,
                repoOwner = repoOption.owner,
                repoName = repoOption.name,
                repoUrl = repoOption.htmlUrl,
                description = repoOption.description,
                defaultBranch = repoOption.defaultBranch,
                isPrivate = repoOption.isPrivate
            )
            _uiState.update { current ->
                if (result.isSuccess) {
                    current.copy(
                        isActionLoading = false,
                        connectedRepo = result.getOrNull(),
                        actionSuccessMessage = "Repository '${repoOption.name}' connected successfully!"
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to connect repository"
                    )
                }
            }
        }
    }

    fun linkCustomRepository(
        teamId: String,
        projectId: String?,
        owner: String,
        name: String,
        url: String,
        branch: String,
        isPrivate: Boolean
    ) {
        viewModelScope.launch {
            val isLeader = _uiState.value.isTeamLeader || repository.isCurrentUserTeamLeader(teamId)
            if (!isLeader) {
                _uiState.update { it.copy(errorMessage = "Access denied: Only the team leader can connect a GitHub repository.") }
                return@launch
            }
            _uiState.update { it.copy(isTeamLeader = true, isActionLoading = true, errorMessage = null) }
            val result = repository.linkRepository(
                teamId = teamId,
                projectId = projectId,
                repoOwner = owner.trim(),
                repoName = name.trim(),
                repoUrl = url.trim(),
                defaultBranch = branch.trim().ifEmpty { "main" },
                isPrivate = isPrivate
            )
            _uiState.update { current ->
                if (result.isSuccess) {
                    current.copy(
                        isActionLoading = false,
                        connectedRepo = result.getOrNull(),
                        actionSuccessMessage = "Repository '${name.trim()}' linked successfully!"
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to link repository"
                    )
                }
            }
        }
    }

    fun disconnectRepository(teamId: String) {
        viewModelScope.launch {
            val isLeader = _uiState.value.isTeamLeader || repository.isCurrentUserTeamLeader(teamId)
            if (!isLeader) {
                _uiState.update { it.copy(errorMessage = "Access denied: Only the team leader can disconnect the GitHub repository.") }
                return@launch
            }
            _uiState.update { it.copy(isTeamLeader = true, isActionLoading = true, errorMessage = null) }
            val result = repository.disconnectRepository(teamId)
            _uiState.update { current ->
                if (result.isSuccess) {
                    current.copy(
                        isActionLoading = false,
                        connectedRepo = null,
                        actionSuccessMessage = "Repository disconnected."
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to disconnect repository"
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(GithubRepoViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = GithubRepositoryImpl(devRolePreferences = prefs)
                return GithubRepoViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
