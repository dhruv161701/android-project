package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class TeamConversation(
    val id: String,
    val teamId: String,
    val teamName: String,
    val memberCount: Int = 1,
    val lastMessageText: String? = null,
    val lastMessageSenderName: String? = null,
    val lastMessageAt: String? = null,
    val unreadCount: Int = 0
) {
    fun toJsonObject(): JsonObject {
        return buildJsonObject {
            put("id", id)
            put("team_id", teamId)
            put("team_name", teamName)
            put("member_count", memberCount)
            put("last_message_text", lastMessageText)
            put("last_message_sender_name", lastMessageSenderName)
            put("last_message_at", lastMessageAt)
            put("unread_count", unreadCount)
        }
    }

    companion object {
        fun fromJsonObject(obj: JsonObject): TeamConversation {
            return TeamConversation(
                id = obj["id"]?.jsonPrimitive?.content ?: "",
                teamId = obj["team_id"]?.jsonPrimitive?.content ?: "",
                teamName = obj["team_name"]?.jsonPrimitive?.content ?: "Project Team",
                memberCount = obj["member_count"]?.jsonPrimitive?.intOrNull ?: 1,
                lastMessageText = obj["last_message_text"]?.jsonPrimitive?.content,
                lastMessageSenderName = obj["last_message_sender_name"]?.jsonPrimitive?.content,
                lastMessageAt = obj["last_message_at"]?.jsonPrimitive?.content,
                unreadCount = obj["unread_count"]?.jsonPrimitive?.intOrNull ?: 0
            )
        }
    }
}
