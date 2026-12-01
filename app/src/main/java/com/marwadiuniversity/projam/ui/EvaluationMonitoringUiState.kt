package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.EvaluationMonitoringResponse

sealed interface EvaluationMonitoringUiState {
    data object Loading : EvaluationMonitoringUiState

    data class Success(
        val monitoring: EvaluationMonitoringResponse,
        val selectedTab: Int = 0, // 0: Teams, 1: Reviewers
        val isRefreshing: Boolean = false,
        val actionSuccessMessage: String? = null,
        val actionErrorMessage: String? = null
    ) : EvaluationMonitoringUiState

    data class Error(val message: String) : EvaluationMonitoringUiState
}
