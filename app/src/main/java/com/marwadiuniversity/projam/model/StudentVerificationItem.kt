package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StudentVerificationItem(
    @SerialName("student_id")
    val studentId: String,
    @SerialName("student_name")
    val studentName: String,
    @SerialName("student_email")
    val studentEmail: String? = null,
    @SerialName("avatar_url")
    val avatarUrl: String? = null,
    @SerialName("team_id")
    val teamId: String,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("is_leader")
    val isLeader: Boolean = false,
    @SerialName("expected_reviewers_count")
    val expectedReviewersCount: Int = 0,
    @SerialName("submitted_evaluations_count")
    val submittedEvaluationsCount: Int = 0,
    @SerialName("calculated_average_score")
    val calculatedAverageScore: Double? = null,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    val percentage: Double = 0.0,
    @SerialName("has_score_discrepancy")
    val hasScoreDiscrepancy: Boolean = false,
    @SerialName("score_spread")
    val scoreSpread: Double = 0.0,
    val status: String = "pending"
) {
    val isComplete: Boolean
        get() = expectedReviewersCount > 0 && submittedEvaluationsCount >= expectedReviewersCount
}
