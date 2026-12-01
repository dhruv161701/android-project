package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReviewerDashboardStats(
    @SerialName("total_assigned_sessions")
    val totalAssignedSessions: Int = 0,
    @SerialName("upcoming_sessions")
    val upcomingSessions: Int = 0,
    @SerialName("today_sessions")
    val todaySessions: Int = 0,
    @SerialName("completed_evaluations")
    val completedEvaluations: Int = 0,
    @SerialName("pending_evaluations")
    val pendingEvaluations: Int = 0
)
