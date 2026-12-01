package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReviewTeamSchedule(
    val id: String = "",
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("team_id")
    val teamId: String,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("leader_name")
    val leaderName: String? = null,
    @SerialName("guide_id")
    val guideId: String? = null,
    @SerialName("guide_name")
    val guideName: String? = null,
    @SerialName("panel_id")
    val panelId: String? = null,
    @SerialName("panel_name")
    val panelName: String? = null,
    @SerialName("scheduled_date")
    val scheduledDate: String,
    @SerialName("start_time")
    val startTime: String,
    @SerialName("end_time")
    val endTime: String,
    val location: String,
    val status: String = "scheduled",
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
) {
    val formattedTimeSlot: String
        get() = "$startTime – $endTime"

    val isPanelAssigned: Boolean
        get() = !panelId.isNullOrBlank()
}
