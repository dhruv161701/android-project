package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReviewerSession(
    @SerialName("schedule_id")
    val scheduleId: String,
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("review_name")
    val reviewName: String,
    @SerialName("review_number")
    val reviewNumber: Int = 1,
    @SerialName("department_id")
    val departmentId: String? = null,
    @SerialName("department_name")
    val departmentName: String? = null,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null,
    @SerialName("scheduled_date")
    val scheduledDate: String? = null,
    @SerialName("start_time")
    val startTime: String? = null,
    @SerialName("end_time")
    val endTime: String? = null,
    val location: String? = null,
    val status: String = "scheduled",
    @SerialName("team_id")
    val teamId: String,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("panel_id")
    val panelId: String,
    @SerialName("panel_name")
    val panelName: String,
    @SerialName("fellow_reviewers_count")
    val fellowReviewersCount: Int = 0,
    @SerialName("total_students_count")
    val totalStudentsCount: Int = 0,
    @SerialName("submitted_evaluations_count")
    val submittedEvaluationsCount: Int = 0,
    @SerialName("draft_evaluations_count")
    val draftEvaluationsCount: Int = 0,
    @SerialName("guide_id")
    val guideId: String? = null,
    @SerialName("guide_name")
    val guideName: String? = null,
    @SerialName("is_guide")
    val isGuide: Boolean = false,
    @SerialName("can_evaluate")
    val canEvaluate: Boolean = true,
    @SerialName("review_partner_name")
    val reviewPartnerName: String? = null
) {
    val isEvaluated: Boolean
        get() = totalStudentsCount > 0 && submittedEvaluationsCount >= totalStudentsCount

    val isPending: Boolean
        get() = !isEvaluated
}
