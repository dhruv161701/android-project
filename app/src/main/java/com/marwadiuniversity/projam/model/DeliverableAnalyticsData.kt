package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OverdueSubmissionItem(
    @SerialName("submission_id")
    val submissionId: String? = null,
    @SerialName("deliverable_id")
    val deliverableId: String = "",
    @SerialName("deliverable_title")
    val deliverableTitle: String = "",
    @SerialName("team_id")
    val teamId: String = "",
    @SerialName("team_name")
    val teamName: String = "",
    @SerialName("project_title")
    val projectTitle: String = "",
    @SerialName("guide_name")
    val guideName: String? = null,
    @SerialName("deadline")
    val deadline: String = "",
    @SerialName("current_status")
    val currentStatus: String = "overdue",
    @SerialName("submitted_at")
    val submittedAt: String? = null
)

@Serializable
data class DeliverableAnalyticsData(
    @SerialName("total_required_deliverables")
    val totalRequiredDeliverables: Int = 0,
    @SerialName("submitted_count")
    val submittedCount: Int = 0,
    @SerialName("pending_count")
    val pendingCount: Int = 0,
    @SerialName("late_count")
    val lateCount: Int = 0,
    @SerialName("revision_requested_count")
    val revisionRequestedCount: Int = 0,
    @SerialName("accepted_count")
    val acceptedCount: Int = 0,
    @SerialName("rejected_count")
    val rejectedCount: Int = 0,
    @SerialName("overdue_submissions")
    val overdueSubmissions: List<OverdueSubmissionItem> = emptyList()
) {
    val complianceRatePercentage: Int
        get() = if (totalRequiredDeliverables > 0) (acceptedCount * 100) / totalRequiredDeliverables else 0
}
