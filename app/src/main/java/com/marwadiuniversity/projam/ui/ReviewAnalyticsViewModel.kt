package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.data.AnalyticsRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.ReviewAnalyticsData
import com.marwadiuniversity.projam.model.ReviewRoundAnalyticsItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class ReviewAnalyticsViewModel(
    private val repository: AnalyticsRepository,
    initialDepartmentId: String? = null,
    initialAcademicPeriodId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReviewAnalyticsUiState>(ReviewAnalyticsUiState.Loading)
    val uiState: StateFlow<ReviewAnalyticsUiState> = _uiState.asStateFlow()

    private var selectedDepartmentId: String? = initialDepartmentId
    private var selectedAcademicPeriodId: String? = initialAcademicPeriodId
    private var selectedRoundId: String? = null
    private var currentStatusFilter: String = "ALL"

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
        if (!silent && currentState !is ReviewAnalyticsUiState.Success) {
            _uiState.value = ReviewAnalyticsUiState.Loading
        } else if (currentState is ReviewAnalyticsUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true, errorMessage = null)
        }

        viewModelScope.launch {
            val deptsResult = repository.getDepartments()
            val periodsResult = repository.getAcademicPeriods(selectedDepartmentId)
            val reviewResult = repository.getReviewAnalytics(
                departmentId = selectedDepartmentId,
                academicPeriodId = selectedAcademicPeriodId,
                roundId = selectedRoundId
            )

            val depts = deptsResult.getOrNull() ?: emptyList()
            val periods = periodsResult.getOrNull() ?: emptyList()

            if (reviewResult.isSuccess) {
                val data = reviewResult.getOrNull() ?: ReviewAnalyticsData()
                val filtered = applyLocalFilters(data.roundBreakdowns, currentStatusFilter)
                _uiState.value = ReviewAnalyticsUiState.Success(
                    reviewData = data,
                    filteredRounds = filtered,
                    departments = depts,
                    academicPeriods = periods,
                    selectedDepartmentId = selectedDepartmentId,
                    selectedAcademicPeriodId = selectedAcademicPeriodId,
                    selectedRoundId = selectedRoundId,
                    statusFilter = currentStatusFilter,
                    isRefreshing = false,
                    errorMessage = null
                )
            } else {
                val errorMsg = reviewResult.exceptionOrNull()?.localizedMessage ?: "Failed to load review analytics."
                if (currentState is ReviewAnalyticsUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, errorMessage = errorMsg)
                } else {
                    _uiState.value = ReviewAnalyticsUiState.Error(errorMsg)
                }
            }
        }
    }

    private fun applyLocalFilters(
        rounds: List<ReviewRoundAnalyticsItem>,
        statusFilter: String
    ): List<ReviewRoundAnalyticsItem> {
        return if (statusFilter != "ALL") {
            rounds.filter { it.status.equals(statusFilter, ignoreCase = true) }
        } else {
            rounds
        }
    }

    fun setStatusFilter(status: String) {
        currentStatusFilter = status
        val currentState = _uiState.value as? ReviewAnalyticsUiState.Success ?: return
        val filtered = applyLocalFilters(currentState.reviewData.roundBreakdowns, currentStatusFilter)
        _uiState.value = currentState.copy(
            filteredRounds = filtered,
            statusFilter = currentStatusFilter
        )
    }

    fun selectRound(roundId: String?) {
        if (selectedRoundId == roundId) return
        selectedRoundId = if (roundId == "all" || roundId.isNullOrBlank()) null else roundId
        loadData()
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
            return ReviewAnalyticsViewModel(repo, departmentId, academicPeriodId) as T
        }
    }
}
