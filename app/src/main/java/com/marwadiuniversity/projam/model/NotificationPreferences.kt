package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationPreferences(
    @SerialName("user_id")
    val userId: String = "",
    @SerialName("team_invitations")
    val teamInvitations: Boolean = true,
    @SerialName("team_activity")
    val teamActivity: Boolean = true,
    @SerialName("chat_messages")
    val chatMessages: Boolean = true,
    @SerialName("guide_updates")
    val guideUpdates: Boolean = true,
    @SerialName("meeting_updates")
    val meetingUpdates: Boolean = true,
    @SerialName("review_schedule")
    val reviewSchedule: Boolean = true,
    @SerialName("evaluation_updates")
    val evaluationUpdates: Boolean = true,
    val announcements: Boolean = true,
    @SerialName("updated_at")
    val updatedAt: String? = null
)
