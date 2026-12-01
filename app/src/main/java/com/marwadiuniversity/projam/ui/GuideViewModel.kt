package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.GuideRepository
import com.marwadiuniversity.projam.data.GuideRepositoryImpl
import com.marwadiuniversity.projam.model.FacultyMember
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GuideViewModel(
    private val guideRepository: GuideRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(GuideUiState(isLoading = true))
    val uiState: StateFlow<GuideUiState> = _uiState.asStateFlow()

    private var currentTeamId: String = ""
    private var searchJob: Job? = null

    init {
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            guideRepository.observeGuideRealtime().collectLatest {
                if (currentTeamId.isNotBlank()) {
                    refreshStatusOnly(currentTeamId)
                }
            }
        }
    }

    fun loadGuideDiscovery(teamId: String) {
        currentTeamId = teamId
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

        viewModelScope.launch {
            val statusResult = guideRepository.getTeamGuideStatus(teamId)
            val facultyResult = guideRepository.getEligibleFaculty(
                department = _uiState.value.selectedDepartment,
                query = _uiState.value.searchQuery
            )

            val status = statusResult.getOrNull()
            val facultyList = facultyResult.getOrDefault(emptyList())

            val depts = facultyList.map { it.department }.distinct().sorted()

            _uiState.value = _uiState.value.copy(
                isLoading = false,
                teamGuideStatus = status,
                facultyList = facultyList,
                departments = if (depts.isNotEmpty()) depts else _uiState.value.departments,
                errorMessage = facultyResult.exceptionOrNull()?.localizedMessage
            )
        }
    }

    private fun refreshStatusOnly(teamId: String) {
        viewModelScope.launch {
            val statusResult = guideRepository.getTeamGuideStatus(teamId)
            statusResult.onSuccess { status ->
                _uiState.value = _uiState.value.copy(teamGuideStatus = status)
            }
        }
    }

    fun filterByDepartment(department: String?) {
        val normalized = if (department == "All" || department == "All Departments") null else department
        _uiState.value = _uiState.value.copy(selectedDepartment = normalized, isLoading = true)

        viewModelScope.launch {
            val facultyResult = guideRepository.getEligibleFaculty(
                department = normalized,
                query = _uiState.value.searchQuery
            )
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                facultyList = facultyResult.getOrDefault(emptyList()),
                errorMessage = facultyResult.exceptionOrNull()?.localizedMessage
            )
        }
    }

    fun searchFaculty(query: String) {
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(searchQuery = query)

        searchJob = viewModelScope.launch {
            val facultyResult = guideRepository.getEligibleFaculty(
                department = _uiState.value.selectedDepartment,
                query = query
            )
            _uiState.value = _uiState.value.copy(
                facultyList = facultyResult.getOrDefault(emptyList())
            )
        }
    }

    fun sendGuideRequest(faculty: FacultyMember, message: String? = null) {
        val status = _uiState.value.teamGuideStatus
        if (status != null && !status.isLeader) {
            _uiState.value = _uiState.value.copy(errorMessage = "Only the team leader can send guide requests.")
            return
        }
        if (status?.hasAssignedGuide == true) {
            _uiState.value = _uiState.value.copy(errorMessage = "This team already has an assigned guide.")
            return
        }
        if (status?.hasPendingRequest == true) {
            _uiState.value = _uiState.value.copy(errorMessage = "A guide request is already pending for this team.")
            return
        }
        if (faculty.isAtCapacity) {
            _uiState.value = _uiState.value.copy(errorMessage = "${faculty.fullName} is currently at maximum team guidance capacity.")
            return
        }

        _uiState.value = _uiState.value.copy(isSubmittingRequest = true, errorMessage = null, actionSuccessMessage = null)

        viewModelScope.launch {
            val result = guideRepository.sendGuideRequest(currentTeamId, faculty.id, message)
            result.onSuccess { createdRequest ->
                val updatedStatus = status?.copy(activeRequest = createdRequest)
                _uiState.value = _uiState.value.copy(
                    isSubmittingRequest = false,
                    teamGuideStatus = updatedStatus,
                    actionSuccessMessage = "Guide request sent to ${faculty.fullName}!"
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isSubmittingRequest = false,
                    errorMessage = ex.localizedMessage ?: "Failed to send guide request."
                )
            }
        }
    }

    fun cancelPendingRequest() {
        val pendingId = _uiState.value.teamGuideStatus?.activeRequest?.id
        if (pendingId.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "No pending request found to cancel.")
            return
        }

        _uiState.value = _uiState.value.copy(isCancellingRequest = true, errorMessage = null, actionSuccessMessage = null)

        viewModelScope.launch {
            val result = guideRepository.cancelGuideRequest(pendingId)
            result.onSuccess {
                val updatedStatus = _uiState.value.teamGuideStatus?.copy(activeRequest = null)
                _uiState.value = _uiState.value.copy(
                    isCancellingRequest = false,
                    teamGuideStatus = updatedStatus,
                    actionSuccessMessage = "Guide request cancelled successfully."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isCancellingRequest = false,
                    errorMessage = ex.localizedMessage ?: "Failed to cancel request."
                )
            }
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(actionSuccessMessage = null, errorMessage = null)
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val prefs = DevRolePreferences.getInstance(context)
            val repo = GuideRepositoryImpl(devRolePreferences = prefs)
            return GuideViewModel(repo) as T
        }
    }
}
