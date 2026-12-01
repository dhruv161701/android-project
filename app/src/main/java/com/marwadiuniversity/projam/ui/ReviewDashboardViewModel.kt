package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.HodRepositoryImpl
import com.marwadiuniversity.projam.data.ReviewRepository
import com.marwadiuniversity.projam.data.ReviewRepositoryImpl
import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReviewDashboardViewModel(
    private val reviewRepository: ReviewRepository,
    private val hodRepository: HodRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewDashboardUiState(isLoading = true))
    val uiState: StateFlow<ReviewDashboardUiState> = _uiState.asStateFlow()

    init {
        loadMetadata()
        loadReviews()
        observeRealtime()
    }

    private fun observeRealtime() {
        reviewRepository.observeReviewRealtime()
            .onEach {
                loadReviews(silent = true)
            }
            .catch { }
            .launchIn(viewModelScope)
    }

    fun loadMetadata() {
        viewModelScope.launch {
            val deptsResult = hodRepository.getDepartments()
            val periodsResult = hodRepository.getAcademicPeriods()

            val depts = deptsResult.getOrDefault(emptyList())
            val periods = periodsResult.getOrDefault(emptyList())

            val activePeriod = periods.firstOrNull { it.isActive } ?: periods.firstOrNull()

            _uiState.update {
                it.copy(
                    departments = depts,
                    academicPeriods = periods,
                    selectedAcademicPeriod = activePeriod
                )
            }
        }
    }

    fun loadReviews(silent: Boolean = false) {
        if (!silent) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        }

        viewModelScope.launch {
            val state = _uiState.value
            val statsResult = reviewRepository.getReviewDashboardStats(
                departmentId = state.selectedDepartment?.id,
                academicPeriodId = state.selectedAcademicPeriod?.id
            )
            val roundsResult = reviewRepository.getReviewRounds(
                departmentId = state.selectedDepartment?.id,
                academicPeriodId = state.selectedAcademicPeriod?.id,
                status = state.selectedStatusFilter,
                query = state.searchQuery
            )

            val stats = statsResult.getOrDefault(state.stats)
            val rounds = roundsResult.getOrDefault(emptyList())

            _uiState.update {
                it.copy(
                    isLoading = false,
                    stats = stats,
                    reviewRounds = rounds,
                    errorMessage = if (roundsResult.isFailure) roundsResult.exceptionOrNull()?.message else null
                )
            }
        }
    }

    fun searchReviews(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadReviews(silent = true)
    }

    fun filterByStatus(status: String) {
        _uiState.update { it.copy(selectedStatusFilter = status) }
        loadReviews(silent = false)
    }

    fun filterByDepartment(department: Department?) {
        _uiState.update { it.copy(selectedDepartment = department) }
        loadReviews(silent = false)
    }

    fun filterByAcademicPeriod(period: AcademicPeriod?) {
        _uiState.update { it.copy(selectedAcademicPeriod = period) }
        loadReviews(silent = false)
    }

    fun createOrEditReviewRound(
        id: String? = null,
        departmentId: String?,
        academicPeriodId: String?,
        name: String,
        description: String?,
        reviewNumber: Int,
        startDate: String,
        endDate: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.upsertReviewRound(
                id = id,
                departmentId = departmentId,
                academicPeriodId = academicPeriodId,
                name = name,
                description = description,
                reviewNumber = reviewNumber,
                startDate = startDate,
                endDate = endDate
            )
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        successMessage = if (id == null) "Review round created successfully." else "Review round updated successfully."
                    )
                }
                loadReviews(silent = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to save review round."
                    )
                }
            }
        }
    }

    fun cancelReviewRound(reviewRoundId: String, reason: String? = null, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.cancelReviewRound(reviewRoundId, reason)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        successMessage = "Review round cancelled."
                    )
                }
                loadReviews(silent = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to cancel review round."
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val reviewRepo = ReviewRepositoryImpl(devRolePreferences = devPrefs)
            val hodRepo = HodRepositoryImpl(devRolePreferences = devPrefs)
            return ReviewDashboardViewModel(reviewRepo, hodRepo) as T
        }
    }
}
