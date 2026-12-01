package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.ReviewerDashboardStats
import com.marwadiuniversity.projam.model.ReviewerSession

sealed interface ReviewerDashboardUiState {
    data object Loading : ReviewerDashboardUiState

    data class Success(
        val stats: ReviewerDashboardStats = ReviewerDashboardStats(),
        val sessions: List<ReviewerSession> = emptyList(),
        val selectedStatusFilter: String = "all",
        val searchQuery: String = "",
        val isRefreshing: Boolean = false,
        val userMessage: String? = null
    ) : ReviewerDashboardUiState {
        val filteredSessions: List<ReviewerSession>
            get() = sessions.filter { session ->
                val matchesFilter = when (selectedStatusFilter) {
                    "pending" -> session.isPending
                    "completed" -> session.isEvaluated
                    else -> true
                }
                val matchesQuery = searchQuery.isBlank() ||
                        session.teamName.contains(searchQuery, ignoreCase = true) ||
                        (session.projectTitle?.contains(searchQuery, ignoreCase = true) == true) ||
                        session.reviewName.contains(searchQuery, ignoreCase = true)
                matchesFilter && matchesQuery
            }
    }

    data class Error(val message: String) : ReviewerDashboardUiState
}
