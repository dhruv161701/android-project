package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AssignedProject
import com.marwadiuniversity.projam.model.FacultyDashboardOverview
import com.marwadiuniversity.projam.model.FacultyReviewScheduleStatus
import com.marwadiuniversity.projam.model.ProjectMonitoringDetails
import com.marwadiuniversity.projam.model.UserProfile

data class FacultyDashboardUiState(
    val isLoading: Boolean = false,
    val facultyProfile: UserProfile? = null,
    val overview: FacultyDashboardOverview = FacultyDashboardOverview(),
    val reviewScheduleStatus: FacultyReviewScheduleStatus = FacultyReviewScheduleStatus(),
    val searchQuery: String = "",
    val statusFilter: String = "All",
    val filteredProjects: List<AssignedProject> = emptyList(),
    val selectedProjectDetails: ProjectMonitoringDetails? = null,
    val isLoadingDetails: Boolean = false,
    val errorMessage: String? = null
)
