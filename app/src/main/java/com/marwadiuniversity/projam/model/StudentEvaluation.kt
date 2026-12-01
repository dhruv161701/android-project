package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CriterionMarkInput(
    @SerialName("criterion_id")
    val criterionId: String,
    @SerialName("marks_obtained")
    val marksObtained: Double,
    val comments: String? = null
)

@Serializable
data class CriterionMarkItem(
    val criterionId: String,
    val criterionName: String,
    val criterionDescription: String? = null,
    val maxMarks: Double,
    val marksObtained: Double? = null,
    val comments: String? = null,
    val validationError: String? = null
) {
    val isFilled: Boolean
        get() = marksObtained != null

    val isValid: Boolean
        get() = marksObtained != null && marksObtained in 0.0..maxMarks
}

@Serializable
data class StudentEvaluation(
    val id: String? = null,
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("schedule_id")
    val scheduleId: String,
    @SerialName("team_id")
    val teamId: String,
    @SerialName("student_id")
    val studentId: String,
    @SerialName("reviewer_id")
    val reviewerId: String,
    val status: String = "draft",
    @SerialName("total_obtained_marks")
    val totalObtainedMarks: Double = 0.0,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    val comments: String? = null,
    @SerialName("submitted_at")
    val submittedAt: String? = null,
    val marks: List<CriterionMarkInput> = emptyList()
) {
    val evaluationStatus: EvaluationStatus
        get() = EvaluationStatus.fromTechnicalName(status)

    val isSubmitted: Boolean
        get() = evaluationStatus == EvaluationStatus.SUBMITTED

    val percentage: Double
        get() = if (maxPossibleMarks > 0) (totalObtainedMarks / maxPossibleMarks) * 100.0 else 0.0
}
