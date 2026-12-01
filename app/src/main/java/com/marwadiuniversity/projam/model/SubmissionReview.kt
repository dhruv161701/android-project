package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SubmissionReview(
    @SerialName("id")
    val id: String = "",
    @SerialName("submission_id")
    val submissionId: String = "",
    @SerialName("reviewer_id")
    val reviewerId: String = "",
    @SerialName("reviewer_name")
    val reviewerName: String? = null,
    @SerialName("action")
    val action: String = "accept", // mark_under_review, accept, reject, request_revision
    @SerialName("feedback")
    val feedback: String? = null,
    @SerialName("document_version_id")
    val documentVersionId: String? = null,
    @SerialName("version_number")
    val versionNumber: Int? = null,
    @SerialName("created_at")
    val createdAt: String = ""
) {
    val actionFormatted: String
        get() = when (action) {
            "mark_under_review" -> "Marked Under Review"
            "accept" -> "Accepted"
            "reject" -> "Rejected"
            "request_revision" -> "Revision Requested"
            else -> action.replaceFirstChar { it.uppercase() }
        }
}
