package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.data.AnalyticsRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.ProjectProgressAnalytics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class ProjectProgressAnalyticsViewModel(
    private val repository: AnalyticsRepository,
    initialDepartmentId: String? = null,
    initialAcademicPeriodId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProjectProgressAnalyticsUiState>(ProjectProgressAnalyticsUiState.Loading)
    val uiState: StateFlow<ProjectProgressAnalyticsUiState> = _uiState.asStateFlow()

    private var selectedDepartmentId: String? = initialDepartmentId
    private var selectedAcademicPeriodId: String? = initialAcademicPeriodId
    private var currentStatusFilter: String = "ALL"
    private var currentSearchQuery: String = ""
    private var currentStalledOnly: Boolean = false
    private var currentOverdueOnly: Boolean = false

    init {
        loadData()
        observeRealtime()
    }

    private fun observeRealtime() {
        repository.observeAnalyticsRealtime()
            .onEach {
                loadData(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadData(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is ProjectProgressAnalyticsUiState.Success) {
            _uiState.value = ProjectProgressAnalyticsUiState.Loading
        } else if (currentState is ProjectProgressAnalyticsUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true, errorMessage = null)
        }

        viewModelScope.launch {
            val deptsResult = repository.getDepartments()
            val periodsResult = repository.getAcademicPeriods(selectedDepartmentId)
            val projectsResult = repository.getProjectProgressAnalytics(
                departmentId = selectedDepartmentId,
                academicPeriodId = selectedAcademicPeriodId,
                status = if (currentStatusFilter == "ALL") null else currentStatusFilter
            )

            val depts = deptsResult.getOrNull() ?: emptyList()
            val periods = periodsResult.getOrNull() ?: emptyList()

            if (projectsResult.isSuccess) {
                val list = projectsResult.getOrNull() ?: emptyList()
                val filtered = applyLocalFilters(list, currentSearchQuery, currentStatusFilter, currentStalledOnly, currentOverdueOnly)
                _uiState.value = ProjectProgressAnalyticsUiState.Success(
                    allProjects = list,
                    filteredProjects = filtered,
                    departments = depts,
                    academicPeriods = periods,
                    selectedDepartmentId = selectedDepartmentId,
                    selectedAcademicPeriodId = selectedAcademicPeriodId,
                    statusFilter = currentStatusFilter,
                    searchQuery = currentSearchQuery,
                    stalledOnly = currentStalledOnly,
                    overdueOnly = currentOverdueOnly,
                    isRefreshing = false,
                    errorMessage = null
                )
            } else {
                val errorMsg = projectsResult.exceptionOrNull()?.localizedMessage ?: "Failed to load project progress analytics."
                if (currentState is ProjectProgressAnalyticsUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, errorMessage = errorMsg)
                } else {
                    _uiState.value = ProjectProgressAnalyticsUiState.Error(errorMsg)
                }
            }
        }
    }

    private fun applyLocalFilters(
        list: List<ProjectProgressAnalytics>,
        query: String,
        status: String,
        stalledOnly: Boolean,
        overdueOnly: Boolean
    ): List<ProjectProgressAnalytics> {
        var result = list
        if (status != "ALL") {
            result = result.filter { it.status.equals(status, ignoreCase = true) }
        }
        if (stalledOnly) {
            result = result.filter { it.isStalled }
        }
        if (overdueOnly) {
            result = result.filter { it.hasOverdueTasks }
        }
        if (query.isNotBlank()) {
            val q = query.trim()
            result = result.filter {
                it.projectTitle.contains(q, ignoreCase = true) ||
                    it.teamName.contains(q, ignoreCase = true) ||
                    (it.guideName?.contains(q, ignoreCase = true) == true)
            }
        }
        return result
    }

    fun setSearchQuery(query: String) {
        currentSearchQuery = query
        updateFilteredState()
    }

    fun setStatusFilter(status: String) {
        currentStatusFilter = status
        updateFilteredState()
    }

    fun toggleStalledOnly(enabled: Boolean) {
        currentStalledOnly = enabled
        updateFilteredState()
    }

    fun toggleOverdueOnly(enabled: Boolean) {
        currentOverdueOnly = enabled
        updateFilteredState()
    }

    fun selectDepartment(deptId: String?) {
        if (selectedDepartmentId == deptId) return
        selectedDepartmentId = if (deptId == "all" || deptId.isNullOrBlank()) null else deptId
        selectedAcademicPeriodId = null
        loadData()
    }

    fun selectAcademicPeriod(periodId: String?) {
        if (selectedAcademicPeriodId == periodId) return
        selectedAcademicPeriodId = if (periodId == "all" || periodId.isNullOrBlank()) null else periodId
        loadData()
    }

    private fun updateFilteredState() {
        val currentState = _uiState.value as? ProjectProgressAnalyticsUiState.Success ?: return
        val filtered = applyLocalFilters(
            currentState.allProjects,
            currentSearchQuery,
            currentStatusFilter,
            currentStalledOnly,
            currentOverdueOnly
        )
        _uiState.value = currentState.copy(
            filteredProjects = filtered,
            searchQuery = currentSearchQuery,
            statusFilter = currentStatusFilter,
            stalledOnly = currentStalledOnly,
            overdueOnly = currentOverdueOnly
        )
    }

    fun refresh() {
        loadData(silent = true)
    }

    class Factory(
        private val context: Context,
        private val departmentId: String? = null,
        private val academicPeriodId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val repo = AnalyticsRepositoryImpl(devRolePreferences = devPrefs)
            return ProjectProgressAnalyticsViewModel(repo, departmentId, academicPeriodId) as T
        }
    }
}
