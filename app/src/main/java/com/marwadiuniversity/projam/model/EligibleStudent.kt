package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class EligibleStudent(
    val id: String,
    val fullName: String,
    val email: String,
    val avatarUrl: String? = null,
    val hasActiveTeam: Boolean = false,
    val isInvitedToTeam: Boolean = false
) {
    val canBeInvited: Boolean get() = !hasActiveTeam && !isInvitedToTeam

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("full_name", fullName)
        put("email", email)
        put("avatar_url", avatarUrl)
        put("has_active_team", hasActiveTeam)
        put("is_invited_to_team", isInvitedToTeam)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): EligibleStudent {
            return EligibleStudent(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                fullName = json["full_name"]?.jsonPrimitive?.contentOrNull ?: "Student",
                email = json["email"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                avatarUrl = json["avatar_url"]?.jsonPrimitive?.contentOrNull,
                hasActiveTeam = json["has_active_team"]?.jsonPrimitive?.booleanOrNull ?: false,
                isInvitedToTeam = json["is_invited_to_team"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }
    }
}
