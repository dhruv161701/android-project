package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.EvaluationRepository
import com.marwadiuniversity.projam.data.EvaluationRepositoryImpl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class ReviewerDashboardViewModel(
    private val repository: EvaluationRepository,
    private val facultyId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReviewerDashboardUiState>(ReviewerDashboardUiState.Loading)
    val uiState: StateFlow<ReviewerDashboardUiState> = _uiState.asStateFlow()

    init {
        loadDashboard()
        observeUpdates()
    }

    private fun observeUpdates() {
        repository.observeEvaluationUpdates()
            .onEach {
                loadDashboard(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadDashboard(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is ReviewerDashboardUiState.Success) {
            _uiState.value = ReviewerDashboardUiState.Loading
        } else if (currentState is ReviewerDashboardUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true)
        }

        viewModelScope.launch {
            val statsResult = repository.getReviewerDashboardStats(facultyId)
            val sessionsResult = repository.getReviewerSessions(facultyId = facultyId)

            if (sessionsResult.isSuccess) {
                val stats = statsResult.getOrNull() ?: com.marwadiuniversity.projam.model.ReviewerDashboardStats()
                val sessions = sessionsResult.getOrNull() ?: emptyList()
                val currentFilter = (currentState as? ReviewerDashboardUiState.Success)?.selectedStatusFilter ?: "all"
                val currentQuery = (currentState as? ReviewerDashboardUiState.Success)?.searchQuery ?: ""

                _uiState.value = ReviewerDashboardUiState.Success(
                    stats = stats,
                    sessions = sessions,
                    selectedStatusFilter = currentFilter,
                    searchQuery = currentQuery,
                    isRefreshing = false
                )
            } else {
                val errorMsg = sessionsResult.exceptionOrNull()?.localizedMessage ?: "Failed to load reviewer dashboard."
                if (currentState is ReviewerDashboardUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, userMessage = errorMsg)
                } else {
                    _uiState.value = ReviewerDashboardUiState.Error(errorMsg)
                }
            }
        }
    }

    fun filterByStatus(status: String) {
        val currentState = _uiState.value
        if (currentState is ReviewerDashboardUiState.Success) {
            _uiState.value = currentState.copy(selectedStatusFilter = status)
        }
    }

    fun searchSessions(query: String) {
        val currentState = _uiState.value
        if (currentState is ReviewerDashboardUiState.Success) {
            _uiState.value = currentState.copy(searchQuery = query)
        }
    }

    fun dismissMessage() {
        val currentState = _uiState.value
        if (currentState is ReviewerDashboardUiState.Success) {
            _uiState.value = currentState.copy(userMessage = null)
        }
    }

    class Factory(
        private val context: Context,
        private val facultyId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ReviewerDashboardViewModel::class.java)) {
                return ReviewerDashboardViewModel(
                    repository = EvaluationRepositoryImpl.getInstance(context),
                    facultyId = facultyId
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
