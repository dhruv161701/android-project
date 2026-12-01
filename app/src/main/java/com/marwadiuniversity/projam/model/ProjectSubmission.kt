package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProjectSubmission(
    @SerialName("id")
    val id: String = "",
    @SerialName("deliverable_id")
    val deliverableId: String = "",
    @SerialName("deliverable_title")
    val deliverableTitle: String = "",
    @SerialName("team_id")
    val teamId: String = "",
    @SerialName("team_name")
    val teamName: String? = null,
    @SerialName("project_id")
    val projectId: String? = null,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("document_id")
    val documentId: String = "",
    @SerialName("document_title")
    val documentTitle: String = "",
    @SerialName("document_version_id")
    val documentVersionId: String = "",
    @SerialName("version_number")
    val versionNumber: Int = 1,
    @SerialName("file_name")
    val fileName: String = "",
    @SerialName("file_size_bytes")
    val fileSizeBytes: Long = 0L,
    @SerialName("file_type")
    val fileType: String = "pdf",
    @SerialName("storage_path")
    val storagePath: String = "",
    @SerialName("submitted_by")
    val submittedBy: String? = null,
    @SerialName("submitter_name")
    val submitterName: String? = null,
    @SerialName("submitted_at")
    val submittedAt: String = "",
    @SerialName("is_late")
    val isLate: Boolean = false,
    @SerialName("status")
    val status: String = "submitted", // submitted, under_review, revision_requested, accepted, rejected
    @SerialName("current_review_feedback")
    val currentReviewFeedback: String? = null,
    @SerialName("reviewed_by")
    val reviewedBy: String? = null,
    @SerialName("reviewer_name")
    val reviewerName: String? = null,
    @SerialName("reviewed_at")
    val reviewedAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null,
    @SerialName("review_history")
    val reviewHistory: List<SubmissionReview> = emptyList()
) {
    val statusEnum: DeliverableSubmissionStatus
        get() = if (isLate && status == "submitted") {
            DeliverableSubmissionStatus.LATE
        } else {
            DeliverableSubmissionStatus.fromTechnicalName(status)
        }
}
