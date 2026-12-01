package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution

data class FacultyDirectoryUiState(
    val isLoading: Boolean = false,
    val facultyList: List<HodFacultyGuideDistribution> = emptyList(),
    val filteredFaculty: List<HodFacultyGuideDistribution> = emptyList(),
    val searchQuery: String = "",
    val departmentFilter: String = "All",
    val isUpdating: Boolean = false,
    val selectedFacultyForEdit: HodFacultyGuideDistribution? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
