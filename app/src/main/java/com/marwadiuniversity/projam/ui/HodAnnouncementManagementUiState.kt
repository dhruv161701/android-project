package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AnnouncementItem

data class HodAnnouncementManagementUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val selectedStatusFilter: String = "all", // "all", "draft", "published", "archived"
    val searchQuery: String = "",
    val announcements: List<AnnouncementItem> = emptyList(),
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
