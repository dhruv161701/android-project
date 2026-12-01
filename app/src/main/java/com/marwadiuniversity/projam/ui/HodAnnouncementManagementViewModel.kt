package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.NotificationRepository
import com.marwadiuniversity.projam.data.NotificationRepositoryImpl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HodAnnouncementManagementViewModel(
    private val repository: NotificationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HodAnnouncementManagementUiState())
    val uiState: StateFlow<HodAnnouncementManagementUiState> = _uiState.asStateFlow()

    init {
        loadAnnouncements()
    }

    fun loadAnnouncements(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val result = repository.getHodAnnouncements(
                status = _uiState.value.selectedStatusFilter,
                query = _uiState.value.searchQuery
            )

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    announcements = result.getOrDefault(current.announcements),
                    errorMessage = if (result.isFailure && !silent) {
                        result.exceptionOrNull()?.message ?: "Failed to load announcements"
                    } else null
                )
            }
        }
    }

    fun setStatusFilter(status: String) {
        _uiState.update { it.copy(selectedStatusFilter = status) }
        loadAnnouncements(silent = true)
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadAnnouncements(silent = true)
    }

    fun saveAnnouncement(
        id: String?,
        title: String,
        message: String,
        category: String,
        targetAudience: String,
        departmentId: String? = null,
        academicPeriodId: String? = null,
        expiresAt: String? = null,
        attachmentUrl: String? = null,
        attachmentName: String? = null,
        publishImmediately: Boolean = false
    ) {
        if (title.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title is required.") }
            return
        }
        if (message.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Message body is required.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val result = repository.upsertAnnouncement(
                id = id,
                title = title,
                message = message,
                category = category,
                targetAudience = targetAudience,
                departmentId = departmentId,
                academicPeriodId = academicPeriodId,
                expiresAt = expiresAt,
                attachmentUrl = attachmentUrl,
                attachmentName = attachmentName
            )

            if (result.isSuccess && publishImmediately) {
                val savedId = result.getOrNull()?.id ?: id
                if (!savedId.isNullOrBlank()) {
                    repository.publishAnnouncement(savedId)
                }
            }

            _uiState.update { current ->
                current.copy(
                    isSaving = false,
                    actionSuccessMessage = if (result.isSuccess) {
                        if (publishImmediately) "Announcement published to recipients!" else "Announcement saved successfully."
                    } else null,
                    errorMessage = if (result.isFailure) result.exceptionOrNull()?.message ?: "Failed to save announcement" else null
                )
            }
            loadAnnouncements(silent = true)
        }
    }

    fun publishAnnouncement(announcementId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val result = repository.publishAnnouncement(announcementId)
            _uiState.update { current ->
                current.copy(
                    isSaving = false,
                    actionSuccessMessage = if (result.isSuccess) "Announcement published to recipients." else null,
                    errorMessage = if (result.isFailure) result.exceptionOrNull()?.message ?: "Failed to publish announcement" else null
                )
            }
            loadAnnouncements(silent = true)
        }
    }

    fun archiveAnnouncement(announcementId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val result = repository.archiveAnnouncement(announcementId)
            _uiState.update { current ->
                current.copy(
                    isSaving = false,
                    actionSuccessMessage = if (result.isSuccess) "Announcement archived." else null,
                    errorMessage = if (result.isFailure) result.exceptionOrNull()?.message ?: "Failed to archive announcement" else null
                )
            }
            loadAnnouncements(silent = true)
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HodAnnouncementManagementViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = NotificationRepositoryImpl(devRolePreferences = prefs)
                return HodAnnouncementManagementViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
