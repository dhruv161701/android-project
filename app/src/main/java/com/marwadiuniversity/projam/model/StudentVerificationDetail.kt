package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CriterionAverageItem(
    @SerialName("criterion_id")
    val criterionId: String,
    @SerialName("criterion_name")
    val criterionName: String,
    val description: String? = null,
    @SerialName("max_marks")
    val maxMarks: Double = 0.0,
    @SerialName("display_order")
    val displayOrder: Int = 1,
    @SerialName("average_marks")
    val averageMarks: Double = 0.0
)

@Serializable
data class ReviewerCriterionMark(
    @SerialName("criterion_id")
    val criterionId: String,
    @SerialName("criterion_name")
    val criterionName: String,
    @SerialName("marks_obtained")
    val marksObtained: Double = 0.0,
    @SerialName("max_marks")
    val maxMarks: Double = 0.0,
    val comments: String? = null
)

@Serializable
data class ReviewerSubmissionItem(
    @SerialName("evaluation_id")
    val evaluationId: String,
    @SerialName("reviewer_id")
    val reviewerId: String,
    @SerialName("reviewer_name")
    val reviewerName: String,
    @SerialName("reviewer_email")
    val reviewerEmail: String? = null,
    @SerialName("total_obtained_marks")
    val totalObtainedMarks: Double = 0.0,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    val comments: String? = null,
    @SerialName("submitted_at")
    val submittedAt: String? = null,
    val marks: List<ReviewerCriterionMark> = emptyList()
)

@Serializable
data class StudentVerificationDetail(
    @SerialName("student_id")
    val studentId: String,
    @SerialName("student_name")
    val studentName: String,
    @SerialName("student_email")
    val studentEmail: String? = null,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("round_name")
    val roundName: String,
    @SerialName("average_score")
    val averageScore: Double = 0.0,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    val percentage: Double = 0.0,
    @SerialName("criteria_averages")
    val criteriaAverages: List<CriterionAverageItem> = emptyList(),
    @SerialName("reviewer_evaluations")
    val reviewerEvaluations: List<ReviewerSubmissionItem> = emptyList()
) {
    val scoreSpread: Double
        get() {
            if (reviewerEvaluations.size < 2) return 0.0
            val maxScore = reviewerEvaluations.maxOfOrNull { it.totalObtainedMarks } ?: 0.0
            val minScore = reviewerEvaluations.minOfOrNull { it.totalObtainedMarks } ?: 0.0
            return maxScore - minScore
        }

    val hasDiscrepancy: Boolean
        get() = scoreSpread > 15.0
}
