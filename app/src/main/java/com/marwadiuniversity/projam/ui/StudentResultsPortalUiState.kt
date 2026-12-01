package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.StudentPublishedResultDetail
import com.marwadiuniversity.projam.model.StudentPublishedResultItem

sealed interface StudentResultsPortalUiState {
    data object Loading : StudentResultsPortalUiState

    data class Success(
        val results: List<StudentPublishedResultItem> = emptyList(),
        val selectedDetail: StudentPublishedResultDetail? = null,
        val isLoadingDetail: Boolean = false,
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null
    ) : StudentResultsPortalUiState

    data class Empty(
        val message: String = "No published review results yet. Results will appear here once officially verified and published by your HOD."
    ) : StudentResultsPortalUiState

    data class Error(val message: String) : StudentResultsPortalUiState
}
