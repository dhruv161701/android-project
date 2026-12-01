package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReviewRound(
    val id: String,
    @SerialName("department_id")
    val departmentId: String = "",
    @SerialName("department_name")
    val departmentName: String = "",
    @SerialName("department_code")
    val departmentCode: String = "",
    @SerialName("academic_period_id")
    val academicPeriodId: String = "",
    @SerialName("academic_period_name")
    val academicPeriodName: String = "",
    val name: String,
    val description: String? = null,
    @SerialName("review_number")
    val reviewNumber: Int = 1,
    @SerialName("start_date")
    val startDate: String,
    @SerialName("end_date")
    val endDate: String,
    val status: String = "draft",
    @SerialName("assigned_teams_count")
    val assignedTeamsCount: Int = 0,
    @SerialName("assigned_faculty_count")
    val assignedFacultyCount: Int = 0,
    @SerialName("total_criteria_count")
    val totalCriteriaCount: Int = 0,
    @SerialName("total_max_marks")
    val totalMaxMarks: Double = 0.0,
    @SerialName("created_by")
    val createdBy: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
) {
    val reviewStatus: ReviewRoundStatus
        get() = ReviewRoundStatus.fromTechnicalName(status)

    val isEditable: Boolean
        get() = reviewStatus == ReviewRoundStatus.DRAFT

    val isPublished: Boolean
        get() = reviewStatus == ReviewRoundStatus.PUBLISHED || reviewStatus == ReviewRoundStatus.IN_PROGRESS || reviewStatus == ReviewRoundStatus.COMPLETED

    val formattedDateRange: String
        get() = if (startDate == endDate || endDate.isBlank()) startDate else "$startDate – $endDate"
}
