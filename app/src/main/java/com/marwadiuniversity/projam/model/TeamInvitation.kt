package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class TeamInvitation(
    val id: String,
    val teamId: String,
    val teamName: String,
    val projectTitle: String,
    val senderId: String,
    val senderName: String,
    val recipientId: String,
    val recipientName: String? = null,
    val recipientEmail: String? = null,
    val status: String = "pending", // "pending", "accepted", "rejected", "expired"
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    val isPending: Boolean get() = status.equals("pending", ignoreCase = true)
    val isAccepted: Boolean get() = status.equals("accepted", ignoreCase = true)
    val isRejected: Boolean get() = status.equals("rejected", ignoreCase = true)

    val statusFormatted: String
        get() = when (status.lowercase()) {
            "pending" -> "Pending"
            "accepted" -> "Accepted"
            "rejected" -> "Rejected"
            "expired" -> "Expired"
            else -> status.replaceFirstChar { it.uppercase() }
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("team_id", teamId)
        put("team_name", teamName)
        put("project_title", projectTitle)
        put("sender_id", senderId)
        put("sender_name", senderName)
        put("recipient_id", recipientId)
        put("recipient_name", recipientName)
        put("recipient_email", recipientEmail)
        put("status", status)
        put("created_at", createdAt)
        put("updated_at", updatedAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): TeamInvitation {
            return TeamInvitation(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamId = json["team_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamName = json["team_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                projectTitle = json["project_title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                senderId = json["sender_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                senderName = json["sender_name"]?.jsonPrimitive?.contentOrNull ?: "Team Leader",
                recipientId = json["recipient_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                recipientName = json["recipient_name"]?.jsonPrimitive?.contentOrNull,
                recipientEmail = json["recipient_email"]?.jsonPrimitive?.contentOrNull,
                status = json["status"]?.jsonPrimitive?.contentOrNull ?: "pending",
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull,
                updatedAt = json["updated_at"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
