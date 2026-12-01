package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.TeamGuideStatus

data class GuideUiState(
    val isLoading: Boolean = false,
    val facultyList: List<FacultyMember> = emptyList(),
    val departments: List<String> = emptyList(),
    val selectedDepartment: String? = null,
    val searchQuery: String = "",
    val teamGuideStatus: TeamGuideStatus? = null,
    val isSubmittingRequest: Boolean = false,
    val isCancellingRequest: Boolean = false,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
