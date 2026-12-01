package com.marwadiuniversity.projam.model

enum class ResultStatus(val technicalName: String, val displayLabel: String) {
    PENDING("pending", "Pending"),
    IN_PROGRESS("in_progress", "In Progress"),
    READY_FOR_VERIFICATION("ready_for_verification", "Ready for Verification"),
    FINALIZED("finalized", "Finalized"),
    PUBLISHED("published", "Published");

    companion object {
        fun fromTechnicalName(name: String?): ResultStatus {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: IN_PROGRESS
        }
    }
}
