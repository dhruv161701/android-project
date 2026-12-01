package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.ReviewAnalyticsData
import com.marwadiuniversity.projam.model.ReviewRoundAnalyticsItem

sealed class ReviewAnalyticsUiState {
    object Loading : ReviewAnalyticsUiState()

    data class Success(
        val reviewData: ReviewAnalyticsData,
        val filteredRounds: List<ReviewRoundAnalyticsItem> = emptyList(),
        val departments: List<Department> = emptyList(),
        val academicPeriods: List<AcademicPeriod> = emptyList(),
        val selectedDepartmentId: String? = null,
        val selectedAcademicPeriodId: String? = null,
        val selectedRoundId: String? = null,
        val statusFilter: String = "ALL", // "ALL", "scheduled", "in_progress", "completed"
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null
    ) : ReviewAnalyticsUiState()

    data class Error(val message: String) : ReviewAnalyticsUiState()
}
