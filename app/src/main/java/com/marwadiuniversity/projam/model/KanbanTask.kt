package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class KanbanTask(
    val id: String,
    val boardId: String = "",
    val teamId: String,
    val title: String,
    val description: String? = null,
    val status: String = TaskStatus.TODO.technicalName,
    val priority: String = TaskPriority.MEDIUM.technicalName,
    val assignedTo: String? = null,
    val assigneeName: String? = null,
    val assigneeAvatarUrl: String? = null,
    val createdBy: String? = null,
    val creatorName: String? = null,
    val dueDate: String? = null,
    val createdAt: String = "",
    val updatedAt: String? = null
) {
    val taskPriority: TaskPriority
        get() = TaskPriority.fromTechnicalName(priority)

    val taskStatus: TaskStatus
        get() = TaskStatus.fromTechnicalName(status)

    fun toJsonObject(): JsonObject {
        return buildJsonObject {
            put("id", id)
            put("board_id", boardId)
            put("team_id", teamId)
            put("title", title)
            put("description", description)
            put("status", status)
            put("priority", priority)
            put("assigned_to", assignedTo)
            put("assignee_name", assigneeName)
            put("assignee_avatar_url", assigneeAvatarUrl)
            put("created_by", createdBy)
            put("creator_name", creatorName)
            put("due_date", dueDate)
            put("created_at", createdAt)
            put("updated_at", updatedAt)
        }
    }

    companion object {
        fun fromJsonObject(obj: JsonObject): KanbanTask {
            fun clean(key: String): String? {
                val str = obj[key]?.jsonPrimitive?.contentOrNull
                return if (str.isNullOrBlank() || str == "null") null else str
            }

            return KanbanTask(
                id = obj["id"]?.jsonPrimitive?.content ?: "",
                boardId = obj["board_id"]?.jsonPrimitive?.content ?: "",
                teamId = obj["team_id"]?.jsonPrimitive?.content ?: "",
                title = obj["title"]?.jsonPrimitive?.content ?: "",
                description = clean("description"),
                status = obj["status"]?.jsonPrimitive?.content ?: TaskStatus.TODO.technicalName,
                priority = obj["priority"]?.jsonPrimitive?.content ?: TaskPriority.MEDIUM.technicalName,
                assignedTo = clean("assigned_to"),
                assigneeName = clean("assignee_name"),
                assigneeAvatarUrl = clean("assignee_avatar_url"),
                createdBy = clean("created_by"),
                creatorName = clean("creator_name"),
                dueDate = clean("due_date"),
                createdAt = obj["created_at"]?.jsonPrimitive?.content ?: "",
                updatedAt = clean("updated_at")
            )
        }
    }
}
