package com.marwadiuniversity.projam.model

enum class TaskPriority(val displayName: String, val technicalName: String) {
    LOW("Low", "low"),
    MEDIUM("Medium", "medium"),
    HIGH("High", "high"),
    URGENT("Urgent", "urgent");

    companion object {
        fun fromTechnicalName(name: String?): TaskPriority {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: MEDIUM
        }
    }
}
