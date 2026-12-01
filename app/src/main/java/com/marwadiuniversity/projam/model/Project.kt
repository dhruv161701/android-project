package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class Project(
    val id: String,
    val teamId: String,
    val title: String,
    val description: String,
    val status: String = "proposed",
    val guideId: String? = null,
    val guideName: String? = null,
    val progressPercentage: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    val statusFormatted: String
        get() = when (status.lowercase()) {
            "proposed" -> "Proposal Submitted"
            "approved" -> "Approved"
            "in_progress" -> "In Progress"
            "completed" -> "Completed"
            "rejected" -> "Rejected"
            else -> status.replaceFirstChar { it.uppercase() }
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("team_id", teamId)
        put("title", title)
        put("description", description)
        put("status", status)
        put("guide_id", guideId)
        put("guide_name", guideName)
        put("progress_percentage", progressPercentage)
        put("created_at", createdAt)
        put("updated_at", updatedAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): Project {
            return Project(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamId = json["team_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                title = json["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                description = json["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                status = json["status"]?.jsonPrimitive?.contentOrNull ?: "proposed",
                guideId = json["guide_id"]?.jsonPrimitive?.contentOrNull,
                guideName = json["guide_name"]?.jsonPrimitive?.contentOrNull,
                progressPercentage = json["progress_percentage"]?.jsonPrimitive?.intOrNull ?: 0,
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull,
                updatedAt = json["updated_at"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
