package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AssignedProject(
    val projectId: String,
    val teamId: String,
    val title: String,
    val description: String,
    val status: String = "in_progress",
    val teamName: String,
    val leaderId: String,
    val leaderName: String = "Team Leader",
    val leaderEmail: String? = null,
    val leaderAvatarUrl: String? = null,
    val memberCount: Int = 1,
    val members: List<TeamMember> = emptyList(),
    val todoCount: Int = 0,
    val inProgressCount: Int = 0,
    val completedCount: Int = 0,
    val totalTasks: Int = 0,
    val completionPercentage: Int = 0,
    val lastActivityAt: String? = null,
    val createdAt: String = "",
    val updatedAt: String = ""
) {
    val statusFormatted: String
        get() = when (status.lowercase()) {
            "proposed" -> "Proposed"
            "approved" -> "Approved"
            "in_progress" -> "In Progress"
            "completed" -> "Completed"
            "rejected" -> "Rejected"
            else -> status.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        }

    val taskSummaryFormatted: String
        get() {
            return if (totalTasks == 0) {
                "No tasks created yet"
            } else {
                "$completedCount of $totalTasks completed ($completionPercentage%)"
            }
        }

    val formattedLastActivity: String
        get() {
            val ts = lastActivityAt ?: updatedAt.ifBlank { createdAt }
            if (ts.isBlank()) return "Active recently"
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val cleaned = ts.take(19)
                val date = inputFormat.parse(cleaned) ?: Date()
                val outputFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).apply {
                    timeZone = TimeZone.getDefault()
                }
                "Updated ${outputFormat.format(date)}"
            } catch (_: Exception) {
                "Updated ${ts.take(10)}"
            }
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("project_id", projectId)
        put("team_id", teamId)
        put("title", title)
        put("description", description)
        put("status", status)
        put("team_name", teamName)
        put("leader_id", leaderId)
        put("leader_name", leaderName)
        put("leader_email", leaderEmail)
        put("leader_avatar_url", leaderAvatarUrl)
        put("member_count", memberCount)
        put("members", buildJsonArray {
            members.forEach { add(it.toJsonObject()) }
        })
        put("todo_count", todoCount)
        put("in_progress_count", inProgressCount)
        put("completed_count", completedCount)
        put("total_tasks", totalTasks)
        put("completion_percentage", completionPercentage)
        put("last_activity_at", lastActivityAt)
        put("created_at", createdAt)
        put("updated_at", updatedAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): AssignedProject {
            val membersArray = json["members"] as? JsonArray
            val membersList = membersArray?.mapNotNull { el ->
                (el as? JsonObject)?.let { TeamMember.fromJsonObject(it) }
            }.orEmpty()

            return AssignedProject(
                projectId = json["project_id"]?.jsonPrimitive?.contentOrNull
                    ?: json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamId = json["team_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                title = json["title"]?.jsonPrimitive?.contentOrNull ?: "Project Title",
                description = json["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                status = json["status"]?.jsonPrimitive?.contentOrNull ?: "in_progress",
                teamName = json["team_name"]?.jsonPrimitive?.contentOrNull ?: "Team",
                leaderId = json["leader_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                leaderName = json["leader_name"]?.jsonPrimitive?.contentOrNull ?: "Team Leader",
                leaderEmail = json["leader_email"]?.jsonPrimitive?.contentOrNull,
                leaderAvatarUrl = json["leader_avatar_url"]?.jsonPrimitive?.contentOrNull,
                memberCount = json["member_count"]?.jsonPrimitive?.intOrNull ?: membersList.size.coerceAtLeast(1),
                members = membersList,
                todoCount = json["todo_count"]?.jsonPrimitive?.intOrNull ?: 0,
                inProgressCount = json["in_progress_count"]?.jsonPrimitive?.intOrNull ?: 0,
                completedCount = json["completed_count"]?.jsonPrimitive?.intOrNull ?: 0,
                totalTasks = json["total_tasks"]?.jsonPrimitive?.intOrNull ?: 0,
                completionPercentage = json["completion_percentage"]?.jsonPrimitive?.intOrNull ?: 0,
                lastActivityAt = json["last_activity_at"]?.jsonPrimitive?.contentOrNull,
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                updatedAt = json["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }
    }
}
