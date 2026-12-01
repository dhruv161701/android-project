package com.marwadiuniversity.projam.model

enum class GuideRequestStatus(val technicalName: String, val displayLabel: String) {
    PENDING("pending", "Pending"),
    ACCEPTED("accepted", "Accepted"),
    REJECTED("rejected", "Rejected"),
    CANCELLED("cancelled", "Cancelled");

    companion object {
        fun fromTechnicalName(name: String?): GuideRequestStatus {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) }
                ?: PENDING
        }
    }
}
