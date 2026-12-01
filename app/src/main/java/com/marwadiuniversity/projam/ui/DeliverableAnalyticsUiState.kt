package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.DeliverableAnalyticsData
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.OverdueSubmissionItem

sealed class DeliverableAnalyticsUiState {
    object Loading : DeliverableAnalyticsUiState()

    data class Success(
        val deliverableData: DeliverableAnalyticsData,
        val filteredOverdueList: List<OverdueSubmissionItem> = emptyList(),
        val departments: List<Department> = emptyList(),
        val academicPeriods: List<AcademicPeriod> = emptyList(),
        val selectedDepartmentId: String? = null,
        val selectedAcademicPeriodId: String? = null,
        val searchQuery: String = "",
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null
    ) : DeliverableAnalyticsUiState()

    data class Error(val message: String) : DeliverableAnalyticsUiState()
}
