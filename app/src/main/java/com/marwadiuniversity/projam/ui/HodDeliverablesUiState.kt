package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.ProjectDeliverable

data class HodDeliverablesUiState(
    val isLoading: Boolean = false,
    val isActionLoading: Boolean = false,
    val deliverables: List<ProjectDeliverable> = emptyList(),
    val selectedStatusFilter: String? = null,
    val searchQuery: String = "",
    val selectedDeliverable: ProjectDeliverable? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
