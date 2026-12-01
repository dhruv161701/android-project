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

class ReviewSummaryViewModel(
    private val repository: EvaluationRepository,
    private val scheduleId: String,
    private val currentFacultyId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReviewSummaryUiState>(ReviewSummaryUiState.Loading)
    val uiState: StateFlow<ReviewSummaryUiState> = _uiState.asStateFlow()

    init {
        loadSummary()
        observeUpdates()
    }

    private fun observeUpdates() {
        repository.observeEvaluationUpdates()
            .onEach {
                loadSummary(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadSummary(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is ReviewSummaryUiState.Success) {
            _uiState.value = ReviewSummaryUiState.Loading
        } else if (currentState is ReviewSummaryUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true)
        }

        viewModelScope.launch {
            val result = repository.getSessionEvaluationSummary(scheduleId, currentFacultyId)
            result.onSuccess { summary ->
                _uiState.value = ReviewSummaryUiState.Success(
                    summary = summary,
                    isRefreshing = false
                )
            }.onFailure { exception ->
                val errorMsg = exception.localizedMessage ?: "Failed to load session evaluation summary."
                if (currentState is ReviewSummaryUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, userMessage = errorMsg)
                } else {
                    _uiState.value = ReviewSummaryUiState.Error(errorMsg)
                }
            }
        }
    }

    fun dismissMessage() {
        val currentState = _uiState.value
        if (currentState is ReviewSummaryUiState.Success) {
            _uiState.value = currentState.copy(userMessage = null)
        }
    }

    class Factory(
        private val context: Context,
        private val scheduleId: String,
        private val currentFacultyId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ReviewSummaryViewModel::class.java)) {
                return ReviewSummaryViewModel(
                    repository = EvaluationRepositoryImpl.getInstance(context),
                    scheduleId = scheduleId,
                    currentFacultyId = currentFacultyId
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
