package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.ProjectProgressAnalytics

sealed class ProjectProgressAnalyticsUiState {
    object Loading : ProjectProgressAnalyticsUiState()

    data class Success(
        val allProjects: List<ProjectProgressAnalytics> = emptyList(),
        val filteredProjects: List<ProjectProgressAnalytics> = emptyList(),
        val departments: List<Department> = emptyList(),
        val academicPeriods: List<AcademicPeriod> = emptyList(),
        val selectedDepartmentId: String? = null,
        val selectedAcademicPeriodId: String? = null,
        val statusFilter: String = "ALL", // "ALL", "in_progress", "completed", "pending"
        val searchQuery: String = "",
        val stalledOnly: Boolean = false,
        val overdueOnly: Boolean = false,
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null
    ) : ProjectProgressAnalyticsUiState() {
        val totalProjectsCount: Int get() = allProjects.size
        val stalledProjectsCount: Int get() = allProjects.count { it.isStalled }
        val overdueTasksCount: Int get() = allProjects.count { it.hasOverdueTasks }
        val averageTaskCompletionPercentage: Int
            get() = if (allProjects.isNotEmpty()) allProjects.map { it.taskCompletionPercentage }.average().toInt() else 0
    }

    data class Error(val message: String) : ProjectProgressAnalyticsUiState()
}
