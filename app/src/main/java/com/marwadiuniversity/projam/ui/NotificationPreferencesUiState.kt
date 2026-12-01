package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.NotificationPreferences

data class NotificationPreferencesUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val preferences: NotificationPreferences = NotificationPreferences(),
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
