package com.marwadiuniversity.projam.model

enum class ReviewRoundStatus(val technicalName: String, val displayName: String) {
    DRAFT("draft", "Draft"),
    PUBLISHED("published", "Published"),
    IN_PROGRESS("in_progress", "In Progress"),
    COMPLETED("completed", "Completed"),
    CANCELLED("cancelled", "Cancelled");

    companion object {
        fun fromTechnicalName(name: String?): ReviewRoundStatus {
            return values().firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: DRAFT
        }
    }
}
