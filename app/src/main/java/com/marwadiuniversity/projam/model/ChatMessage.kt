package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val teamId: String,
    val senderId: String,
    val senderName: String,
    val senderAvatarUrl: String? = null,
    val messageText: String,
    val isDeleted: Boolean = false,
    val createdAt: String,
    val updatedAt: String? = null,
    val isMine: Boolean = false
) {
    fun toJsonObject(): JsonObject {
        return buildJsonObject {
            put("id", id)
            put("conversation_id", conversationId)
            put("team_id", teamId)
            put("sender_id", senderId)
            put("sender_name", senderName)
            put("sender_avatar_url", senderAvatarUrl)
            put("message_text", messageText)
            put("is_deleted", isDeleted)
            put("created_at", createdAt)
            put("updated_at", updatedAt)
            put("is_mine", isMine)
        }
    }

    companion object {
        fun fromJsonObject(obj: JsonObject, currentUserId: String? = null): ChatMessage {
            val senderId = obj["sender_id"]?.jsonPrimitive?.content ?: ""
            val isDeleted = obj["is_deleted"]?.jsonPrimitive?.booleanOrNull ?: false
            val text = if (isDeleted) {
                "This message was deleted"
            } else {
                obj["message_text"]?.jsonPrimitive?.content ?: ""
            }

            val isMineVal = obj["is_mine"]?.jsonPrimitive?.booleanOrNull
                ?: if (currentUserId != null) (senderId == currentUserId) else false

            return ChatMessage(
                id = obj["id"]?.jsonPrimitive?.content ?: "",
                conversationId = obj["conversation_id"]?.jsonPrimitive?.content ?: "",
                teamId = obj["team_id"]?.jsonPrimitive?.content ?: "",
                senderId = senderId,
                senderName = obj["sender_name"]?.jsonPrimitive?.content ?: "Team Member",
                senderAvatarUrl = obj["sender_avatar_url"]?.jsonPrimitive?.content,
                messageText = text,
                isDeleted = isDeleted,
                createdAt = obj["created_at"]?.jsonPrimitive?.content ?: "",
                updatedAt = obj["updated_at"]?.jsonPrimitive?.content,
                isMine = isMineVal
            )
        }
    }
}
