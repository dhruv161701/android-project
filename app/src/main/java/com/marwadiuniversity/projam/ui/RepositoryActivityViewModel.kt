package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.GithubRepository
import com.marwadiuniversity.projam.data.GithubRepositoryImpl
import com.marwadiuniversity.projam.model.GithubActivityData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RepositoryActivityViewModel(
    private val repository: GithubRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RepositoryActivityUiState())
    val uiState: StateFlow<RepositoryActivityUiState> = _uiState.asStateFlow()

    fun loadActivity(teamId: String, forceRefresh: Boolean = false) {
        viewModelScope.launch {
            if (forceRefresh) {
                _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            } else {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val repoResult = repository.getConnectedRepository(teamId)
            val activityResult = repository.getRepositoryActivity(teamId, forceRefresh = forceRefresh)

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isRefreshing = false,
                    repository = repoResult.getOrNull() ?: current.repository,
                    activity = activityResult.getOrDefault(current.activity),
                    errorMessage = if (activityResult.isFailure) {
                        activityResult.exceptionOrNull()?.message ?: "Failed to load repository activity"
                    } else null,
                    actionSuccessMessage = if (forceRefresh && activityResult.isSuccess) {
                        "Repository activity refreshed."
                    } else current.actionSuccessMessage
                )
            }
        }
    }

    fun selectTab(tab: RepositoryActivityTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(RepositoryActivityViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = GithubRepositoryImpl(devRolePreferences = prefs)
                return RepositoryActivityViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
