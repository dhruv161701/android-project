package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.ResultRepository
import com.marwadiuniversity.projam.data.ResultRepositoryImpl
import com.marwadiuniversity.projam.model.HodResultDashboardStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class HodResultDashboardViewModel(
    private val repository: ResultRepository,
    private val departmentId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<HodResultDashboardUiState>(HodResultDashboardUiState.Loading)
    val uiState: StateFlow<HodResultDashboardUiState> = _uiState.asStateFlow()

    init {
        loadData()
        observeUpdates()
    }

    private fun observeUpdates() {
        repository.observeResultUpdates()
            .onEach {
                loadData(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadData(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is HodResultDashboardUiState.Success) {
            _uiState.value = HodResultDashboardUiState.Loading
        } else if (currentState is HodResultDashboardUiState.Success) {
            _uiState.value = currentState.copy(
                isRefreshing = true,
                actionSuccessMessage = if (silent) currentState.actionSuccessMessage else null,
                actionErrorMessage = if (silent) currentState.actionErrorMessage else null
            )
        }

        viewModelScope.launch {
            val statsResult = repository.getHodResultDashboardStats(departmentId)
            val roundsResult = repository.getHodResultRounds(departmentId = departmentId)

            if (roundsResult.isSuccess) {
                val stats = statsResult.getOrNull() ?: HodResultDashboardStats()
                val rounds = roundsResult.getOrNull() ?: emptyList()
                val latestState = _uiState.value as? HodResultDashboardUiState.Success
                val selectedFilter = latestState?.selectedFilter ?: "ALL"
                val searchQuery = latestState?.searchQuery ?: ""
                val successMsg = if (silent) latestState?.actionSuccessMessage else null
                val errorMsg = if (silent) latestState?.actionErrorMessage else null

                _uiState.value = HodResultDashboardUiState.Success(
                    stats = stats,
                    rounds = rounds,
                    selectedFilter = selectedFilter,
                    searchQuery = searchQuery,
                    isRefreshing = false,
                    actionSuccessMessage = successMsg,
                    actionErrorMessage = errorMsg
                )
            } else {
                if (currentState is HodResultDashboardUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false)
                } else {
                    _uiState.value = HodResultDashboardUiState.Error(
                        roundsResult.exceptionOrNull()?.localizedMessage ?: "Failed to load result management data"
                    )
                }
            }
        }
    }

    fun setFilter(filter: String) {
        val currentState = _uiState.value as? HodResultDashboardUiState.Success ?: return
        _uiState.value = currentState.copy(selectedFilter = filter)
    }

    fun setSearchQuery(query: String) {
        val currentState = _uiState.value as? HodResultDashboardUiState.Success ?: return
        _uiState.value = currentState.copy(searchQuery = query)
    }

    fun finalizeResults(roundId: String, hodId: String? = null) {
        val currentState = _uiState.value as? HodResultDashboardUiState.Success ?: return
        viewModelScope.launch {
            val result = repository.finalizeReviewRoundResults(roundId, hodId)
            if (result.isSuccess) {
                val statsResult = repository.getHodResultDashboardStats(departmentId)
                val roundsResult = repository.getHodResultRounds(departmentId = departmentId)
                val stats = statsResult.getOrNull() ?: currentState.stats
                val rounds = roundsResult.getOrNull() ?: currentState.rounds
                _uiState.value = currentState.copy(
                    stats = stats,
                    rounds = rounds,
                    isRefreshing = false,
                    actionSuccessMessage = "Results successfully finalized and frozen for review round.",
                    actionErrorMessage = null
                )
            } else {
                _uiState.value = currentState.copy(
                    actionErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to finalize results."
                )
            }
        }
    }

    fun publishResults(roundId: String, hodId: String? = null) {
        val currentState = _uiState.value as? HodResultDashboardUiState.Success ?: return
        viewModelScope.launch {
            val result = repository.publishReviewRoundResults(roundId, hodId)
            if (result.isSuccess) {
                val statsResult = repository.getHodResultDashboardStats(departmentId)
                val roundsResult = repository.getHodResultRounds(departmentId = departmentId)
                val stats = statsResult.getOrNull() ?: currentState.stats
                val rounds = roundsResult.getOrNull() ?: currentState.rounds
                _uiState.value = currentState.copy(
                    stats = stats,
                    rounds = rounds,
                    isRefreshing = false,
                    actionSuccessMessage = "Results officially published! Visible to authorized students.",
                    actionErrorMessage = null
                )
            } else {
                _uiState.value = currentState.copy(
                    actionErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to publish results."
                )
            }
        }
    }

    fun clearMessages() {
        val currentState = _uiState.value as? HodResultDashboardUiState.Success ?: return
        _uiState.value = currentState.copy(actionSuccessMessage = null, actionErrorMessage = null)
    }

    class Factory(
        private val context: Context,
        private val departmentId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val repo = ResultRepositoryImpl(devRolePreferences = devPrefs)
            return HodResultDashboardViewModel(repo, departmentId) as T
        }
    }
}
