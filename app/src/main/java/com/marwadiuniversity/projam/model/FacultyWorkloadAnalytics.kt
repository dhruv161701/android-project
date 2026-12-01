package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FacultyWorkloadAnalytics(
    @SerialName("faculty_id")
    val facultyId: String = "",
    @SerialName("faculty_name")
    val facultyName: String = "",
    @SerialName("department")
    val department: String = "",
    @SerialName("designation")
    val designation: String = "",
    @SerialName("assigned_teams_count")
    val assignedTeamsCount: Int = 0,
    @SerialName("max_teams_capacity")
    val maxTeamsCapacity: Int = 3,
    @SerialName("available_capacity")
    val availableCapacity: Int = 3,
    @SerialName("pending_guide_requests_count")
    val pendingGuideRequestsCount: Int = 0,
    @SerialName("recorded_meetings_count")
    val recordedMeetingsCount: Int = 0,
    @SerialName("review_responsibilities_count")
    val reviewResponsibilitiesCount: Int = 0,
    @SerialName("pending_review_evaluations_count")
    val pendingReviewEvaluationsCount: Int = 0
) {
    val capacityUtilizationPercentage: Int
        get() = if (maxTeamsCapacity > 0) ((assignedTeamsCount * 100) / maxTeamsCapacity).coerceAtMost(100) else 0

    val capacityStatusLabel: String
        get() = when {
            assignedTeamsCount > maxTeamsCapacity -> "Over Capacity ($assignedTeamsCount/$maxTeamsCapacity)"
            assignedTeamsCount == maxTeamsCapacity -> "At Capacity ($assignedTeamsCount/$maxTeamsCapacity)"
            else -> "Available ($availableCapacity slots left)"
        }
}
