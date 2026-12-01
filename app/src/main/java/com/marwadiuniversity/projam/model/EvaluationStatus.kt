package com.marwadiuniversity.projam.model

enum class EvaluationStatus(val technicalName: String) {
    NOT_STARTED("not_started"),
    DRAFT("draft"),
    SUBMITTED("submitted");

    companion object {
        fun fromTechnicalName(name: String?): EvaluationStatus {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: NOT_STARTED
        }
    }
}
