package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EligibleReviewTeam(
    @SerialName("team_id")
    val teamId: String,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("project_id")
    val projectId: String? = null,
    @SerialName("leader_name")
    val leaderName: String? = null,
    @SerialName("leader_email")
    val leaderEmail: String? = null,
    @SerialName("guide_id")
    val guideId: String? = null,
    @SerialName("guide_name")
    val guideName: String? = null,
    @SerialName("department_id")
    val departmentId: String? = null,
    @SerialName("is_assigned_to_review")
    val isAssignedToReview: Boolean = false
)
