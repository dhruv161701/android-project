package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class FacultyDashboardOverview(
    val totalAssignedTeams: Int = 0,
    val totalActiveProjects: Int = 0,
    val projectsNearingCompletion: Int = 0,
    val totalMeetingsCount: Int = 0,
    val assignedProjects: List<AssignedProject> = emptyList(),
    val recentMeetings: List<MeetingRecord> = emptyList()
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("total_assigned_teams", totalAssignedTeams)
        put("total_active_projects", totalActiveProjects)
        put("projects_nearing_completion", projectsNearingCompletion)
        put("total_meetings_count", totalMeetingsCount)
        put("assigned_projects", buildJsonArray {
            assignedProjects.forEach { add(it.toJsonObject()) }
        })
        put("recent_meetings", buildJsonArray {
            recentMeetings.forEach { add(it.toJsonObject()) }
        })
    }

    companion object {
        fun fromJsonObject(json: JsonObject): FacultyDashboardOverview {
            val projectsArray = json["assigned_projects"] as? JsonArray
            val projectsList = projectsArray?.mapNotNull { el ->
                (el as? JsonObject)?.let { AssignedProject.fromJsonObject(it) }
            }.orEmpty()

            val meetingsArray = json["recent_meetings"] as? JsonArray
            val meetingsList = meetingsArray?.mapNotNull { el ->
                (el as? JsonObject)?.let { MeetingRecord.fromJsonObject(it) }
            }.orEmpty()

            return FacultyDashboardOverview(
                totalAssignedTeams = json["total_assigned_teams"]?.jsonPrimitive?.intOrNull
                    ?: projectsList.size,
                totalActiveProjects = json["total_active_projects"]?.jsonPrimitive?.intOrNull
                    ?: projectsList.count { it.status.lowercase() in listOf("approved", "in_progress") },
                projectsNearingCompletion = json["projects_nearing_completion"]?.jsonPrimitive?.intOrNull
                    ?: projectsList.count { it.completionPercentage >= 70 && it.totalTasks > 0 },
                totalMeetingsCount = json["total_meetings_count"]?.jsonPrimitive?.intOrNull
                    ?: meetingsList.size,
                assignedProjects = projectsList,
                recentMeetings = meetingsList
            )
        }
    }
}
