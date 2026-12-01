package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.NotificationRepository
import com.marwadiuniversity.projam.data.NotificationRepositoryImpl
import com.marwadiuniversity.projam.model.NotificationPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotificationPreferencesViewModel(
    private val repository: NotificationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationPreferencesUiState())
    val uiState: StateFlow<NotificationPreferencesUiState> = _uiState.asStateFlow()

    init {
        loadPreferences()
    }

    fun loadPreferences() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = repository.getPreferences()
            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    preferences = result.getOrDefault(current.preferences),
                    errorMessage = if (result.isFailure) result.exceptionOrNull()?.message ?: "Failed to load preferences" else null
                )
            }
        }
    }

    fun updateToggle(
        teamInvitations: Boolean? = null,
        teamActivity: Boolean? = null,
        chatMessages: Boolean? = null,
        guideUpdates: Boolean? = null,
        meetingUpdates: Boolean? = null,
        reviewSchedule: Boolean? = null,
        evaluationUpdates: Boolean? = null,
        announcements: Boolean? = null
    ) {
        val current = _uiState.value.preferences
        val updated = current.copy(
            teamInvitations = teamInvitations ?: current.teamInvitations,
            teamActivity = teamActivity ?: current.teamActivity,
            chatMessages = chatMessages ?: current.chatMessages,
            guideUpdates = guideUpdates ?: current.guideUpdates,
            meetingUpdates = meetingUpdates ?: current.meetingUpdates,
            reviewSchedule = reviewSchedule ?: current.reviewSchedule,
            evaluationUpdates = evaluationUpdates ?: current.evaluationUpdates,
            announcements = announcements ?: current.announcements
        )
        _uiState.update { it.copy(preferences = updated) }
        savePreferences(updated)
    }

    private fun savePreferences(preferences: NotificationPreferences) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val result = repository.updatePreferences(preferences)
            _uiState.update { current ->
                current.copy(
                    isSaving = false,
                    actionSuccessMessage = if (result.isSuccess) "Preferences updated." else null,
                    errorMessage = if (result.isFailure) result.exceptionOrNull()?.message ?: "Failed to save preferences" else null
                )
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(NotificationPreferencesViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = NotificationRepositoryImpl(devRolePreferences = prefs)
                return NotificationPreferencesViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
