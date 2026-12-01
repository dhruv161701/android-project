package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReviewDashboardStats(
    @SerialName("total_review_rounds")
    val totalReviewRounds: Int = 0,
    @SerialName("draft_review_rounds")
    val draftReviewRounds: Int = 0,
    @SerialName("scheduled_review_rounds")
    val scheduledReviewRounds: Int = 0,
    @SerialName("published_review_rounds")
    val publishedReviewRounds: Int = 0,
    @SerialName("completed_review_rounds")
    val completedReviewRounds: Int = 0,
    @SerialName("total_teams_assigned_upcoming")
    val totalTeamsAssignedUpcoming: Int = 0
)
