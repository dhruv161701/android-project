package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.data.AnalyticsRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.HodAnalyticsSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class HodAnalyticsOverviewViewModel(
    private val repository: AnalyticsRepository,
    initialDepartmentId: String? = null,
    initialAcademicPeriodId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<HodAnalyticsOverviewUiState>(HodAnalyticsOverviewUiState.Loading)
    val uiState: StateFlow<HodAnalyticsOverviewUiState> = _uiState.asStateFlow()

    private var selectedDepartmentId: String? = initialDepartmentId
    private var selectedAcademicPeriodId: String? = initialAcademicPeriodId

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
        if (!silent && currentState !is HodAnalyticsOverviewUiState.Success) {
            _uiState.value = HodAnalyticsOverviewUiState.Loading
        } else if (currentState is HodAnalyticsOverviewUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true, errorMessage = null)
        }

        viewModelScope.launch {
            val deptsResult = repository.getDepartments()
            val periodsResult = repository.getAcademicPeriods(selectedDepartmentId)
            val summaryResult = repository.getHodAnalyticsSummary(selectedDepartmentId, selectedAcademicPeriodId)

            val depts = deptsResult.getOrNull() ?: emptyList()
            val periods = periodsResult.getOrNull() ?: emptyList()

            if (summaryResult.isSuccess) {
                val summary = summaryResult.getOrNull() ?: HodAnalyticsSummary()
                _uiState.value = HodAnalyticsOverviewUiState.Success(
                    summary = summary,
                    departments = depts,
                    academicPeriods = periods,
                    selectedDepartmentId = selectedDepartmentId,
                    selectedAcademicPeriodId = selectedAcademicPeriodId,
                    isRefreshing = false,
                    errorMessage = null
                )
            } else {
                val errorMsg = summaryResult.exceptionOrNull()?.localizedMessage ?: "Failed to load department analytics."
                if (currentState is HodAnalyticsOverviewUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, errorMessage = errorMsg)
                } else {
                    _uiState.value = HodAnalyticsOverviewUiState.Error(errorMsg)
                }
            }
        }
    }

    fun selectDepartment(deptId: String?) {
        if (selectedDepartmentId == deptId) return
        selectedDepartmentId = if (deptId == "all" || deptId.isNullOrBlank()) null else deptId
        selectedAcademicPeriodId = null // Reset period when department changes
        loadData()
    }

    fun selectAcademicPeriod(periodId: String?) {
        if (selectedAcademicPeriodId == periodId) return
        selectedAcademicPeriodId = if (periodId == "all" || periodId.isNullOrBlank()) null else periodId
        loadData()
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
            return HodAnalyticsOverviewViewModel(repo, departmentId, academicPeriodId) as T
        }
    }
}
