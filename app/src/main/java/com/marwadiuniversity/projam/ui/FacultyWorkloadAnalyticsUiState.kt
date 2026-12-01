package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.FacultyWorkloadAnalytics

sealed class FacultyWorkloadAnalyticsUiState {
    object Loading : FacultyWorkloadAnalyticsUiState()

    data class Success(
        val allFaculty: List<FacultyWorkloadAnalytics> = emptyList(),
        val filteredFaculty: List<FacultyWorkloadAnalytics> = emptyList(),
        val departments: List<Department> = emptyList(),
        val academicPeriods: List<AcademicPeriod> = emptyList(),
        val selectedDepartmentId: String? = null,
        val selectedAcademicPeriodId: String? = null,
        val capacityFilter: String = "ALL", // "ALL", "AVAILABLE", "AT_CAPACITY", "OVER_CAPACITY"
        val searchQuery: String = "",
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null
    ) : FacultyWorkloadAnalyticsUiState() {
        val totalFacultyCount: Int get() = allFaculty.size
        val totalMentorCapacity: Int get() = allFaculty.sumOf { it.maxTeamsCapacity }
        val totalAssignedTeams: Int get() = allFaculty.sumOf { it.assignedTeamsCount }
        val totalAvailableSlots: Int get() = allFaculty.sumOf { it.availableCapacity }
        val totalRecordedMeetings: Int get() = allFaculty.sumOf { it.recordedMeetingsCount }
        val totalPendingReviews: Int get() = allFaculty.sumOf { it.pendingReviewEvaluationsCount }
        val overallCapacityUtilizationPercentage: Int
            get() = if (totalMentorCapacity > 0) ((totalAssignedTeams * 100) / totalMentorCapacity).coerceAtMost(100) else 0
    }

    data class Error(val message: String) : FacultyWorkloadAnalyticsUiState()
}
