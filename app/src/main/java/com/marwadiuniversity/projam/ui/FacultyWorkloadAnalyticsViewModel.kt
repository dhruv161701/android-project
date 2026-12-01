package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.data.AnalyticsRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.FacultyWorkloadAnalytics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class FacultyWorkloadAnalyticsViewModel(
    private val repository: AnalyticsRepository,
    initialDepartmentId: String? = null,
    initialAcademicPeriodId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<FacultyWorkloadAnalyticsUiState>(FacultyWorkloadAnalyticsUiState.Loading)
    val uiState: StateFlow<FacultyWorkloadAnalyticsUiState> = _uiState.asStateFlow()

    private var selectedDepartmentId: String? = initialDepartmentId
    private var selectedAcademicPeriodId: String? = initialAcademicPeriodId
    private var currentCapacityFilter: String = "ALL"
    private var currentSearchQuery: String = ""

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
        if (!silent && currentState !is FacultyWorkloadAnalyticsUiState.Success) {
            _uiState.value = FacultyWorkloadAnalyticsUiState.Loading
        } else if (currentState is FacultyWorkloadAnalyticsUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true, errorMessage = null)
        }

        viewModelScope.launch {
            val deptsResult = repository.getDepartments()
            val periodsResult = repository.getAcademicPeriods(selectedDepartmentId)
            val workloadResult = repository.getFacultyWorkloadAnalytics(
                departmentId = selectedDepartmentId,
                academicPeriodId = selectedAcademicPeriodId
            )

            val depts = deptsResult.getOrNull() ?: emptyList()
            val periods = periodsResult.getOrNull() ?: emptyList()

            if (workloadResult.isSuccess) {
                val list = workloadResult.getOrNull() ?: emptyList()
                val filtered = applyLocalFilters(list, currentSearchQuery, currentCapacityFilter)
                _uiState.value = FacultyWorkloadAnalyticsUiState.Success(
                    allFaculty = list,
                    filteredFaculty = filtered,
                    departments = depts,
                    academicPeriods = periods,
                    selectedDepartmentId = selectedDepartmentId,
                    selectedAcademicPeriodId = selectedAcademicPeriodId,
                    capacityFilter = currentCapacityFilter,
                    searchQuery = currentSearchQuery,
                    isRefreshing = false,
                    errorMessage = null
                )
            } else {
                val errorMsg = workloadResult.exceptionOrNull()?.localizedMessage ?: "Failed to load faculty workload analytics."
                if (currentState is FacultyWorkloadAnalyticsUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, errorMessage = errorMsg)
                } else {
                    _uiState.value = FacultyWorkloadAnalyticsUiState.Error(errorMsg)
                }
            }
        }
    }

    private fun applyLocalFilters(
        list: List<FacultyWorkloadAnalytics>,
        query: String,
        capacityFilter: String
    ): List<FacultyWorkloadAnalytics> {
        var result = list
        result = when (capacityFilter) {
            "AVAILABLE" -> result.filter { it.availableCapacity > 0 }
            "AT_CAPACITY" -> result.filter { it.assignedTeamsCount == it.maxTeamsCapacity }
            "OVER_CAPACITY" -> result.filter { it.assignedTeamsCount > it.maxTeamsCapacity }
            else -> result
        }

        if (query.isNotBlank()) {
            val q = query.trim()
            result = result.filter {
                it.facultyName.contains(q, ignoreCase = true) ||
                    it.department.contains(q, ignoreCase = true) ||
                    it.designation.contains(q, ignoreCase = true)
            }
        }
        return result
    }

    fun setSearchQuery(query: String) {
        currentSearchQuery = query
        updateFilteredState()
    }

    fun setCapacityFilter(filter: String) {
        currentCapacityFilter = filter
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
        val currentState = _uiState.value as? FacultyWorkloadAnalyticsUiState.Success ?: return
        val filtered = applyLocalFilters(currentState.allFaculty, currentSearchQuery, currentCapacityFilter)
        _uiState.value = currentState.copy(
            filteredFaculty = filtered,
            searchQuery = currentSearchQuery,
            capacityFilter = currentCapacityFilter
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
            return FacultyWorkloadAnalyticsViewModel(repo, departmentId, academicPeriodId) as T
        }
    }
}
