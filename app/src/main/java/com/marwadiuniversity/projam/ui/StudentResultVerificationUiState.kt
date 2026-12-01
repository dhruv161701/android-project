package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.StudentVerificationDetail
import com.marwadiuniversity.projam.model.StudentVerificationItem

sealed interface StudentResultVerificationUiState {
    data object Loading : StudentResultVerificationUiState

    data class Success(
        val roundId: String,
        val roundName: String = "",
        val students: List<StudentVerificationItem> = emptyList(),
        val selectedStudentDetail: StudentVerificationDetail? = null,
        val isLoadingDetail: Boolean = false,
        val searchQuery: String = "",
        val filterDiscrepanciesOnly: Boolean = false,
        val isRefreshing: Boolean = false,
        val actionSuccessMessage: String? = null,
        val actionErrorMessage: String? = null
    ) : StudentResultVerificationUiState {
        val filteredStudents: List<StudentVerificationItem>
            get() = students.filter { item ->
                val matchesDiscrepancy = if (filterDiscrepanciesOnly) item.hasScoreDiscrepancy else true
                val matchesSearch = searchQuery.isBlank() ||
                        item.studentName.contains(searchQuery, ignoreCase = true) ||
                        item.teamName.contains(searchQuery, ignoreCase = true) ||
                        item.projectTitle?.contains(searchQuery, ignoreCase = true) == true
                matchesDiscrepancy && matchesSearch
            }
    }

    data class Error(val message: String) : StudentResultVerificationUiState
}
