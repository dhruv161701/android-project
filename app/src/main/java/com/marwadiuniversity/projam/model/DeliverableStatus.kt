package com.marwadiuniversity.projam.model

import kotlinx.serialization.Serializable

@Serializable
enum class DeliverableSubmissionStatus(val technicalName: String, val displayName: String) {
    NOT_SUBMITTED("not_submitted", "Not Submitted"),
    DRAFT("draft", "Draft"),
    SUBMITTED("submitted", "Submitted"),
    UNDER_REVIEW("under_review", "Under Review"),
    REVISION_REQUESTED("revision_requested", "Revision Requested"),
    ACCEPTED("accepted", "Accepted"),
    REJECTED("rejected", "Rejected"),
    LATE("late", "Late Submission");

    companion object {
        fun fromTechnicalName(name: String?): DeliverableSubmissionStatus {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: NOT_SUBMITTED
        }
    }
}
