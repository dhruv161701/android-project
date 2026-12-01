package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.FacultyRepository
import com.marwadiuniversity.projam.data.FacultyRepositoryImpl
import com.marwadiuniversity.projam.model.MeetingRecord
import com.marwadiuniversity.projam.model.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MeetingRecordsViewModel(
    private val authRepository: AuthRepository,
    private val facultyRepository: FacultyRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MeetingRecordsUiState())
    val uiState: StateFlow<MeetingRecordsUiState> = _uiState.asStateFlow()

    private var currentTeamId: String = ""

    fun init(teamId: String, teamName: String = "", projectTitle: String = "") {
        currentTeamId = teamId
        val currentUser = authRepository.getCurrentUserProfile()
        val isFaculty = currentUser?.role == UserRole.GUIDE_FACULTY

        _uiState.value = _uiState.value.copy(
            teamId = teamId,
            teamName = teamName,
            projectTitle = projectTitle,
            isFacultyGuide = isFaculty
        )
        loadRecords(teamId)
        observeRealtime(teamId)
    }

    private fun observeRealtime(teamId: String) {
        viewModelScope.launch {
            facultyRepository.observeFacultyRealtime(teamId).collectLatest {
                loadRecords(teamId, silent = true)
            }
        }
    }

    fun loadRecords(teamId: String = currentTeamId, silent: Boolean = false) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }

        viewModelScope.launch {
            val result = facultyRepository.getTeamMeetingRecords(teamId)
            result.onSuccess { list ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    meetingRecords = list.sortedByDescending { it.meetingDate }
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = ex.localizedMessage ?: "Failed to load meeting records."
                )
            }
        }
    }

    fun createMeetingRecord(meetingDateIso: String, notes: String) {
        if (!_uiState.value.isFacultyGuide) {
            _uiState.value = _uiState.value.copy(errorMessage = "Only the assigned faculty guide can add meeting records.")
            return
        }
        val trimmed = notes.trim()
        if (trimmed.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Meeting notes cannot be empty.")
            return
        }
        if (_uiState.value.isSubmitting) return

        _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, actionSuccessMessage = null)

        viewModelScope.launch {
            val result = facultyRepository.createMeetingRecord(currentTeamId, meetingDateIso, trimmed)
            result.onSuccess { created ->
                val current = _uiState.value.meetingRecords
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    meetingRecords = (listOf(created) + current).sortedByDescending { it.meetingDate },
                    actionSuccessMessage = "Meeting record added successfully."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = ex.localizedMessage ?: "Failed to create meeting record."
                )
            }
        }
    }

    fun updateMeetingRecord(recordId: String, meetingDateIso: String, notes: String) {
        if (!_uiState.value.isFacultyGuide) {
            _uiState.value = _uiState.value.copy(errorMessage = "Only the assigned faculty guide can edit meeting records.")
            return
        }
        val trimmed = notes.trim()
        if (trimmed.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Meeting notes cannot be empty.")
            return
        }
        if (_uiState.value.isSubmitting) return

        _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, actionSuccessMessage = null)

        viewModelScope.launch {
            val result = facultyRepository.updateMeetingRecord(recordId, meetingDateIso, trimmed)
            result.onSuccess { updated ->
                val updatedList = _uiState.value.meetingRecords.map {
                    if (it.id == updated.id) updated else it
                }.sortedByDescending { it.meetingDate }

                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    editingRecord = null,
                    meetingRecords = updatedList,
                    actionSuccessMessage = "Meeting record updated."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = ex.localizedMessage ?: "Failed to update meeting record."
                )
            }
        }
    }

    fun deleteMeetingRecord(recordId: String) {
        if (!_uiState.value.isFacultyGuide) {
            _uiState.value = _uiState.value.copy(errorMessage = "Only the assigned faculty guide can delete meeting records.")
            return
        }
        if (_uiState.value.isDeleting) return

        _uiState.value = _uiState.value.copy(isDeleting = true, errorMessage = null, actionSuccessMessage = null)

        viewModelScope.launch {
            val result = facultyRepository.deleteMeetingRecord(recordId)
            result.onSuccess {
                val updatedList = _uiState.value.meetingRecords.filterNot { it.id == recordId }
                _uiState.value = _uiState.value.copy(
                    isDeleting = false,
                    meetingRecords = updatedList,
                    actionSuccessMessage = "Meeting record deleted."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isDeleting = false,
                    errorMessage = ex.localizedMessage ?: "Failed to delete meeting record."
                )
            }
        }
    }

    fun setEditingRecord(record: MeetingRecord?) {
        _uiState.value = _uiState.value.copy(editingRecord = record)
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(actionSuccessMessage = null, errorMessage = null)
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val prefs = DevRolePreferences.getInstance(context)
            val authRepo = AuthRepositoryImpl(devRolePreferences = prefs)
            val facultyRepo = FacultyRepositoryImpl.getInstance(context)
            return MeetingRecordsViewModel(authRepo, facultyRepo) as T
        }
    }
}
