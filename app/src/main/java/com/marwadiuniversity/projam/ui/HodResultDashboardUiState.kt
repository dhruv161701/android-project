package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.HodResultDashboardStats
import com.marwadiuniversity.projam.model.HodResultRoundItem

sealed interface HodResultDashboardUiState {
    data object Loading : HodResultDashboardUiState

    data class Success(
        val stats: HodResultDashboardStats = HodResultDashboardStats(),
        val rounds: List<HodResultRoundItem> = emptyList(),
        val selectedFilter: String = "ALL", // ALL, in_progress, ready_for_verification, finalized, published
        val searchQuery: String = "",
        val isRefreshing: Boolean = false,
        val actionSuccessMessage: String? = null,
        val actionErrorMessage: String? = null
    ) : HodResultDashboardUiState {
        val filteredRounds: List<HodResultRoundItem>
            get() = rounds.filter { item ->
                val matchesFilter = if (selectedFilter == "ALL") true else item.resultStatus.equals(selectedFilter, ignoreCase = true)
                val matchesSearch = searchQuery.isBlank() ||
                        item.name.contains(searchQuery, ignoreCase = true) ||
                        item.departmentName?.contains(searchQuery, ignoreCase = true) == true
                matchesFilter && matchesSearch
            }
    }

    data class Error(val message: String) : HodResultDashboardUiState
}
