package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.GuideRequest

enum class GuideRequestTab {
    PENDING,
    ACCEPTED,
    REJECTED
}

data class FacultyRequestsUiState(
    val isLoading: Boolean = false,
    val selectedTab: GuideRequestTab = GuideRequestTab.PENDING,
    val allRequests: List<GuideRequest> = emptyList(),
    val displayedRequests: List<GuideRequest> = emptyList(),
    val pendingCount: Int = 0,
    val acceptedCount: Int = 0,
    val rejectedCount: Int = 0,
    val isProcessingAction: Boolean = false,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null,
    val selectedRequestForDetails: GuideRequest? = null
)
