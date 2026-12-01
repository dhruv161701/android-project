package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HodResultDashboardStats(
    @SerialName("total_review_rounds")
    val totalReviewRounds: Int = 0,
    @SerialName("awaiting_evaluation")
    val awaitingEvaluation: Int = 0,
    @SerialName("ready_for_verification")
    val readyForVerification: Int = 0,
    @SerialName("awaiting_publication")
    val awaitingPublication: Int = 0,
    @SerialName("published_reviews")
    val publishedReviews: Int = 0,
    @SerialName("total_students_with_published_results")
    val totalStudentsWithPublishedResults: Int = 0
)
