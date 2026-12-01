package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReviewRoundAnalyticsItem(
    @SerialName("round_id")
    val roundId: String = "",
    @SerialName("round_title")
    val roundTitle: String = "",
    @SerialName("status")
    val status: String = "scheduled",
    @SerialName("scheduled_teams_count")
    val scheduledTeamsCount: Int = 0,
    @SerialName("completed_evaluations_count")
    val completedEvaluationsCount: Int = 0,
    @SerialName("pending_evaluations_count")
    val pendingEvaluationsCount: Int = 0,
    @SerialName("published_results_count")
    val publishedResultsCount: Int = 0,
    @SerialName("average_score")
    val averageScore: Double? = null
) {
    val completionPercentage: Int
        get() {
            val total = completedEvaluationsCount + pendingEvaluationsCount
            return if (total > 0) (completedEvaluationsCount * 100) / total else 0
        }
}

@Serializable
data class ReviewAnalyticsData(
    @SerialName("total_rounds")
    val totalRounds: Int = 0,
    @SerialName("active_rounds")
    val activeRounds: Int = 0,
    @SerialName("completed_rounds")
    val completedRounds: Int = 0,
    @SerialName("total_scheduled_teams")
    val totalScheduledTeams: Int = 0,
    @SerialName("total_completed_evaluations")
    val totalCompletedEvaluations: Int = 0,
    @SerialName("total_pending_evaluations")
    val totalPendingEvaluations: Int = 0,
    @SerialName("total_published_results")
    val totalPublishedResults: Int = 0,
    @SerialName("total_unpublished_results")
    val totalUnpublishedResults: Int = 0,
    @SerialName("round_breakdowns")
    val roundBreakdowns: List<ReviewRoundAnalyticsItem> = emptyList()
) {
    val overallEvaluationCompletionPercentage: Int
        get() {
            val total = totalCompletedEvaluations + totalPendingEvaluations
            return if (total > 0) (totalCompletedEvaluations * 100) / total else 0
        }
}
