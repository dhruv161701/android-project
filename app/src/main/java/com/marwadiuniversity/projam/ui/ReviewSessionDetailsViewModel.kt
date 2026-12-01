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

class ReviewSessionDetailsViewModel(
    private val repository: EvaluationRepository,
    private val scheduleId: String,
    private val currentFacultyId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReviewSessionDetailsUiState>(ReviewSessionDetailsUiState.Loading)
    val uiState: StateFlow<ReviewSessionDetailsUiState> = _uiState.asStateFlow()

    init {
        loadSessionDetails()
        observeUpdates()
    }

    private fun observeUpdates() {
        repository.observeEvaluationUpdates()
            .onEach {
                loadSessionDetails(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadSessionDetails(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is ReviewSessionDetailsUiState.Success) {
            _uiState.value = ReviewSessionDetailsUiState.Loading
        } else if (currentState is ReviewSessionDetailsUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true)
        }

        viewModelScope.launch {
            val result = repository.getReviewSessionDetails(scheduleId, currentFacultyId)
            result.onSuccess { details ->
                val isSoleReviewer = details.panelFaculty.isEmpty() || details.panelFaculty.all { it.isSelf } || details.panelFaculty.size <= 1
                val isGuide = !isSoleReviewer && (details.isGuide || (!currentFacultyId.isNullOrBlank() && details.guideId == currentFacultyId))
                val finalDetails = details.copy(
                    isGuide = isGuide,
                    canEvaluate = !isGuide || isSoleReviewer
                )
                _uiState.value = ReviewSessionDetailsUiState.Success(
                    details = finalDetails,
                    isRefreshing = false
                )
            }.onFailure { exception ->
                val errorMsg = exception.localizedMessage ?: "Failed to load review session details."
                if (currentState is ReviewSessionDetailsUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, userMessage = errorMsg)
                } else {
                    _uiState.value = ReviewSessionDetailsUiState.Error(errorMsg)
                }
            }
        }
    }

    fun dismissMessage() {
        val currentState = _uiState.value
        if (currentState is ReviewSessionDetailsUiState.Success) {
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
            if (modelClass.isAssignableFrom(ReviewSessionDetailsViewModel::class.java)) {
                return ReviewSessionDetailsViewModel(
                    repository = EvaluationRepositoryImpl.getInstance(context),
                    scheduleId = scheduleId,
                    currentFacultyId = currentFacultyId
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
