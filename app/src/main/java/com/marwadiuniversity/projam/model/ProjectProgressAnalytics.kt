package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProjectProgressAnalytics(
    @SerialName("project_id")
    val projectId: String = "",
    @SerialName("project_title")
    val projectTitle: String = "",
    @SerialName("team_id")
    val teamId: String = "",
    @SerialName("team_name")
    val teamName: String = "",
    @SerialName("guide_name")
    val guideName: String? = null,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null,
    @SerialName("status")
    val status: String = "in_progress",
    @SerialName("completed_tasks_count")
    val completedTasksCount: Int = 0,
    @SerialName("total_tasks_count")
    val totalTasksCount: Int = 0,
    @SerialName("deliverable_status")
    val deliverableStatus: String = "pending",
    @SerialName("last_activity_date")
    val lastActivityDate: String = "",
    @SerialName("is_stalled")
    val isStalled: Boolean = false,
    @SerialName("has_overdue_tasks")
    val hasOverdueTasks: Boolean = false
) {
    val taskCompletionPercentage: Int
        get() = if (totalTasksCount > 0) (completedTasksCount * 100) / totalTasksCount else 0
}
