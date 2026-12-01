package com.marwadiuniversity.projam.model

enum class TaskStatus(val displayName: String, val technicalName: String) {
    TODO("To Do", "todo"),
    IN_PROGRESS("In Progress", "in_progress"),
    COMPLETED("Completed", "completed");

    companion object {
        fun fromTechnicalName(name: String?): TaskStatus {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: TODO
        }
    }
}
