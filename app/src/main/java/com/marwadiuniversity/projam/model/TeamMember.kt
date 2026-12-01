package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class TeamMember(
    val id: String,
    val teamId: String,
    val userId: String,
    val role: String = "member", // "leader" or "member"
    val fullName: String = "Student",
    val email: String? = null,
    val avatarUrl: String? = null,
    val isActive: Boolean = true,
    val createdAt: String? = null
) {
    val isLeader: Boolean
        get() = role.equals("leader", ignoreCase = true)

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("team_id", teamId)
        put("user_id", userId)
        put("role", role)
        put("full_name", fullName)
        put("email", email)
        put("avatar_url", avatarUrl)
        put("is_active", isActive)
        put("created_at", createdAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): TeamMember {
            return TeamMember(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamId = json["team_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                userId = json["user_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                role = json["role"]?.jsonPrimitive?.contentOrNull ?: "member",
                fullName = json["full_name"]?.jsonPrimitive?.contentOrNull ?: "Student",
                email = json["email"]?.jsonPrimitive?.contentOrNull,
                avatarUrl = json["avatar_url"]?.jsonPrimitive?.contentOrNull,
                isActive = json["is_active"]?.jsonPrimitive?.booleanOrNull ?: true,
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
