package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.ReviewDashboardStats
import com.marwadiuniversity.projam.model.ReviewRound

data class ReviewDashboardUiState(
    val isLoading: Boolean = false,
    val stats: ReviewDashboardStats = ReviewDashboardStats(),
    val reviewRounds: List<ReviewRound> = emptyList(),
    val departments: List<Department> = emptyList(),
    val academicPeriods: List<AcademicPeriod> = emptyList(),
    val selectedDepartment: Department? = null,
    val selectedAcademicPeriod: AcademicPeriod? = null,
    val selectedStatusFilter: String = "all",
    val searchQuery: String = "",
    val errorMessage: String? = null,
    val successMessage: String? = null
)
