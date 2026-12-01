package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.data.AnalyticsRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.DeliverableAnalyticsData
import com.marwadiuniversity.projam.model.OverdueSubmissionItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class DeliverableAnalyticsViewModel(
    private val repository: AnalyticsRepository,
    initialDepartmentId: String? = null,
    initialAcademicPeriodId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<DeliverableAnalyticsUiState>(DeliverableAnalyticsUiState.Loading)
    val uiState: StateFlow<DeliverableAnalyticsUiState> = _uiState.asStateFlow()

    private var selectedDepartmentId: String? = initialDepartmentId
    private var selectedAcademicPeriodId: String? = initialAcademicPeriodId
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
        if (!silent && currentState !is DeliverableAnalyticsUiState.Success) {
            _uiState.value = DeliverableAnalyticsUiState.Loading
        } else if (currentState is DeliverableAnalyticsUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true, errorMessage = null)
        }

        viewModelScope.launch {
            val deptsResult = repository.getDepartments()
            val periodsResult = repository.getAcademicPeriods(selectedDepartmentId)
            val deliverableResult = repository.getDeliverableAnalytics(
                departmentId = selectedDepartmentId,
                academicPeriodId = selectedAcademicPeriodId
            )

            val depts = deptsResult.getOrNull() ?: emptyList()
            val periods = periodsResult.getOrNull() ?: emptyList()

            if (deliverableResult.isSuccess) {
                val data = deliverableResult.getOrNull() ?: DeliverableAnalyticsData()
                val filtered = applyLocalFilters(data.overdueSubmissions, currentSearchQuery)
                _uiState.value = DeliverableAnalyticsUiState.Success(
                    deliverableData = data,
                    filteredOverdueList = filtered,
                    departments = depts,
                    academicPeriods = periods,
                    selectedDepartmentId = selectedDepartmentId,
                    selectedAcademicPeriodId = selectedAcademicPeriodId,
                    searchQuery = currentSearchQuery,
                    isRefreshing = false,
                    errorMessage = null
                )
            } else {
                val errorMsg = deliverableResult.exceptionOrNull()?.localizedMessage ?: "Failed to load deliverable analytics."
                if (currentState is DeliverableAnalyticsUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, errorMessage = errorMsg)
                } else {
                    _uiState.value = DeliverableAnalyticsUiState.Error(errorMsg)
                }
            }
        }
    }

    private fun applyLocalFilters(
        list: List<OverdueSubmissionItem>,
        query: String
    ): List<OverdueSubmissionItem> {
        return if (query.isNotBlank()) {
            val q = query.trim()
            list.filter {
                it.deliverableTitle.contains(q, ignoreCase = true) ||
                    it.teamName.contains(q, ignoreCase = true) ||
                    it.projectTitle.contains(q, ignoreCase = true) ||
                    (it.guideName?.contains(q, ignoreCase = true) == true)
            }
        } else {
            list
        }
    }

    fun setSearchQuery(query: String) {
        currentSearchQuery = query
        val currentState = _uiState.value as? DeliverableAnalyticsUiState.Success ?: return
        val filtered = applyLocalFilters(currentState.deliverableData.overdueSubmissions, currentSearchQuery)
        _uiState.value = currentState.copy(
            filteredOverdueList = filtered,
            searchQuery = currentSearchQuery
        )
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
            return DeliverableAnalyticsViewModel(repo, departmentId, academicPeriodId) as T
        }
    }
}
