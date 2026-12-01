package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SessionPanelFacultyMember(
    @SerialName("faculty_id")
    val facultyId: String,
    @SerialName("faculty_name")
    val facultyName: String,
    val role: String = "member",
    @SerialName("is_self")
    val isSelf: Boolean = false
) {
    val isChair: Boolean
        get() = role.equals("chair", ignoreCase = true)
}

@Serializable
data class ReviewSessionDetails(
    @SerialName("schedule_id")
    val scheduleId: String,
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("review_name")
    val reviewName: String,
    @SerialName("review_number")
    val reviewNumber: Int = 1,
    @SerialName("scheduled_date")
    val scheduledDate: String? = null,
    @SerialName("start_time")
    val startTime: String? = null,
    @SerialName("end_time")
    val endTime: String? = null,
    val location: String? = null,
    @SerialName("session_status")
    val sessionStatus: String = "scheduled",
    @SerialName("round_status")
    val roundStatus: String = "published",
    @SerialName("team_id")
    val teamId: String,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("project_description")
    val projectDescription: String? = null,
    @SerialName("guide_id")
    val guideId: String? = null,
    @SerialName("guide_name")
    val guideName: String? = null,
    @SerialName("is_guide")
    val isGuide: Boolean = false,
    @SerialName("can_evaluate")
    val canEvaluate: Boolean = true,
    @SerialName("panel_id")
    val panelId: String,
    @SerialName("panel_name")
    val panelName: String,
    @SerialName("panel_faculty")
    val panelFaculty: List<SessionPanelFacultyMember> = emptyList(),
    val criteria: List<EvaluationCriterion> = emptyList(),
    val students: List<SessionStudentItem> = emptyList()
) {
    val totalMaxMarks: Double
        get() = criteria.sumOf { it.maxMarks }

    val chairMember: SessionPanelFacultyMember?
        get() = panelFaculty.firstOrNull { it.isChair }

    val isEvaluated: Boolean
        get() = students.isNotEmpty() && students.all { it.status == EvaluationStatus.SUBMITTED }
}
