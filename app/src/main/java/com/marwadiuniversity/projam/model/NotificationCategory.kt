package com.marwadiuniversity.projam.model

enum class NotificationCategory(val technicalName: String, val displayLabel: String) {
    ALL("all", "All"),
    TEAM_INVITATION("team_invitation", "Team Invitations"),
    TEAM_ACTIVITY("team_activity", "Team Activity"),
    CHAT("chat", "Chat"),
    GUIDE_UPDATE("guide_update", "Guide Updates"),
    MEETING_UPDATE("meeting_update", "Meetings"),
    REVIEW_SCHEDULE("review_schedule", "Reviews"),
    EVALUATION_UPDATE("evaluation_update", "Evaluations & Results"),
    ANNOUNCEMENT("announcement", "Announcements"),
    SYSTEM("system", "System Alerts");

    companion object {
        fun fromTechnicalName(name: String?): NotificationCategory {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: SYSTEM
        }
    }
}
