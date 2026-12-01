package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.ReviewSessionDetails

sealed interface ReviewSessionDetailsUiState {
    data object Loading : ReviewSessionDetailsUiState

    data class Success(
        val details: ReviewSessionDetails,
        val isRefreshing: Boolean = false,
        val userMessage: String? = null
    ) : ReviewSessionDetailsUiState

    data class GuideConflict(
        val teamName: String,
        val guideName: String,
        val message: String
    ) : ReviewSessionDetailsUiState

    data class Error(val message: String) : ReviewSessionDetailsUiState
}
