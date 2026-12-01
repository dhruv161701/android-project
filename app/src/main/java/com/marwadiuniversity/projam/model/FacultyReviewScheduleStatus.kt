package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FacultyReviewScheduleStatus(
    @SerialName("status_code")
    val statusCode: String = "NO_REVIEWS", // "ACTIVE", "UPCOMING", "ENDED", "NO_REVIEWS"
    @SerialName("status_message")
    val statusMessage: String = "No review sessions scheduled",
    @SerialName("can_enter")
    val canEnter: Boolean = false,
    @SerialName("is_active")
    val isActive: Boolean = false,
    @SerialName("round_id")
    val roundId: String? = null,
    @SerialName("round_name")
    val roundName: String? = null,
    @SerialName("display_date")
    val displayDate: String? = null,
    @SerialName("total_assigned_sessions")
    val totalAssignedSessions: Int = 0,
    @SerialName("server_timestamp")
    val serverTimestamp: String? = null,
    val timezone: String = "Asia/Kolkata"
) {
    val isSessionActive: Boolean
        get() = statusCode.equals("ACTIVE", ignoreCase = true) || canEnter

    val isUpcoming: Boolean
        get() = statusCode.equals("UPCOMING", ignoreCase = true)

    val isEnded: Boolean
        get() = statusCode.equals("ENDED", ignoreCase = true)
}
