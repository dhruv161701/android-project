package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.SessionEvaluationSummary

sealed interface ReviewSummaryUiState {
    data object Loading : ReviewSummaryUiState

    data class Success(
        val summary: SessionEvaluationSummary,
        val isRefreshing: Boolean = false,
        val userMessage: String? = null
    ) : ReviewSummaryUiState

    data class Error(val message: String) : ReviewSummaryUiState
}
