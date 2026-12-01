package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StudentPublishedCriterion(
    @SerialName("criterion_id")
    val criterionId: String? = null,
    @SerialName("criterion_name")
    val criterionName: String,
    val description: String? = null,
    @SerialName("max_marks")
    val maxMarks: Double = 0.0,
    @SerialName("obtained_marks")
    val obtainedMarks: Double = 0.0
)

@Serializable
data class StudentPublishedResultItem(
    @SerialName("result_id")
    val resultId: String,
    @SerialName("student_id")
    val studentId: String? = null,
    @SerialName("student_name")
    val studentName: String? = null,
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("review_name")
    val reviewName: String,
    @SerialName("review_number")
    val reviewNumber: Int = 1,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null,
    @SerialName("department_name")
    val departmentName: String? = null,
    @SerialName("published_at")
    val publishedAt: String? = null,
    @SerialName("total_obtained_marks")
    val totalObtainedMarks: Double = 0.0,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    val percentage: Double = 0.0,
    val status: String = "published"
)

@Serializable
data class StudentPublishedResultDetail(
    @SerialName("result_id")
    val resultId: String,
    @SerialName("student_id")
    val studentId: String? = null,
    @SerialName("student_name")
    val studentName: String? = null,
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("review_name")
    val reviewName: String,
    @SerialName("review_number")
    val reviewNumber: Int = 1,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null,
    @SerialName("published_at")
    val publishedAt: String? = null,
    @SerialName("total_obtained_marks")
    val totalObtainedMarks: Double = 0.0,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    val percentage: Double = 0.0,
    val status: String = "published",
    @SerialName("criterion_breakdown")
    val criterionBreakdown: List<StudentPublishedCriterion> = emptyList()
)
