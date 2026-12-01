package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.HodAnalyticsSummary

sealed class HodAnalyticsOverviewUiState {
    object Loading : HodAnalyticsOverviewUiState()

    data class Success(
        val summary: HodAnalyticsSummary,
        val departments: List<Department> = emptyList(),
        val academicPeriods: List<AcademicPeriod> = emptyList(),
        val selectedDepartmentId: String? = null,
        val selectedAcademicPeriodId: String? = null,
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null
    ) : HodAnalyticsOverviewUiState()

    data class Error(val message: String) : HodAnalyticsOverviewUiState()
}
