package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.EvaluationRepository
import com.marwadiuniversity.projam.data.EvaluationRepositoryImpl
import com.marwadiuniversity.projam.data.FacultyRepository
import com.marwadiuniversity.projam.data.FacultyRepositoryImpl
import com.marwadiuniversity.projam.model.AssignedProject
import com.marwadiuniversity.projam.model.FacultyReviewScheduleStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FacultyDashboardViewModel(
    private val authRepository: AuthRepository,
    private val facultyRepository: FacultyRepository,
    private val evaluationRepository: EvaluationRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(FacultyDashboardUiState(isLoading = true))
    val uiState: StateFlow<FacultyDashboardUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        loadDashboard()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            facultyRepository.observeFacultyRealtime().collectLatest {
                loadDashboard(silent = true)
            }
        }
        viewModelScope.launch {
            evaluationRepository?.observeEvaluationUpdates()?.collectLatest {
                loadDashboard(silent = true)
            }
        }
    }

    fun loadDashboard(silent: Boolean = false) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }
        val profile = authRepository.getCurrentUserProfile()

        viewModelScope.launch {
            val overviewResult = facultyRepository.getFacultyDashboardOverview()
            val reviewStatus = evaluationRepository?.getFacultyReviewScheduleStatus(profile?.id)?.getOrNull()
                ?: FacultyReviewScheduleStatus()

            overviewResult.onSuccess { overview ->
                val filtered = applyFilters(overview.assignedProjects, _uiState.value.searchQuery, _uiState.value.statusFilter)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    facultyProfile = profile,
                    overview = overview,
                    reviewScheduleStatus = reviewStatus,
                    filteredProjects = filtered,
                    errorMessage = null
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    facultyProfile = profile,
                    reviewScheduleStatus = reviewStatus,
                    errorMessage = ex.localizedMessage ?: "Failed to load faculty dashboard."
                )
            }
        }
    }

    fun searchAssignedProjects(query: String) {
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(searchQuery = query)

        val all = _uiState.value.overview.assignedProjects
        _uiState.value = _uiState.value.copy(
            filteredProjects = applyFilters(all, query, _uiState.value.statusFilter)
        )
    }

    fun filterByStatus(status: String) {
        _uiState.value = _uiState.value.copy(statusFilter = status)
        val all = _uiState.value.overview.assignedProjects
        _uiState.value = _uiState.value.copy(
            filteredProjects = applyFilters(all, _uiState.value.searchQuery, status)
        )
    }

    private fun applyFilters(
        projects: List<AssignedProject>,
        query: String,
        status: String
    ): List<AssignedProject> {
        return projects.filter { project ->
            val matchesQuery = query.isBlank() ||
                project.title.contains(query, ignoreCase = true) ||
                project.teamName.contains(query, ignoreCase = true)

            val matchesStatus = status.equals("All", ignoreCase = true) ||
                project.status.equals(status, ignoreCase = true) ||
                project.status.replace("_", " ").equals(status.replace("_", " "), ignoreCase = true)

            matchesQuery && matchesStatus
        }
    }

    fun selectProject(projectId: String) {
        _uiState.value = _uiState.value.copy(isLoadingDetails = true)
        viewModelScope.launch {
            val result = facultyRepository.getProjectMonitoringDetails(projectId)
            result.onSuccess { details ->
                _uiState.value = _uiState.value.copy(
                    selectedProjectDetails = details,
                    isLoadingDetails = false
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoadingDetails = false,
                    errorMessage = ex.localizedMessage ?: "Failed to load project details."
                )
            }
        }
    }

    fun loadProjectMonitoringDetails(projectId: String) = selectProject(projectId)

    fun clearSelectedProject() {
        _uiState.value = _uiState.value.copy(selectedProjectDetails = null)
    }

    fun clearErrorMessage() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.signOut()
            onSignedOut()
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val prefs = DevRolePreferences.getInstance(context)
            val authRepo = AuthRepositoryImpl(devRolePreferences = prefs)
            val facultyRepo = FacultyRepositoryImpl.getInstance(context)
            val evalRepo = EvaluationRepositoryImpl(devRolePreferences = prefs)
            return FacultyDashboardViewModel(authRepo, facultyRepo, evalRepo) as T
        }
    }
}
