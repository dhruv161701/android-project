package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class FacultyMember(
    val id: String,
    val fullName: String,
    val email: String,
    val avatarUrl: String? = null,
    val department: String = "Computer Engineering",
    val designation: String = "Assistant Professor",
    val cabinLocation: String? = null,
    val maxTeams: Int? = 5,
    val activeTeamsCount: Int = 0,
    val isAvailable: Boolean = true
) {
    val isAtCapacity: Boolean get() = (maxTeams != null) && (activeTeamsCount >= maxTeams)
    val canTakeMoreTeams: Boolean get() = isAvailable && !isAtCapacity

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("full_name", fullName)
        put("email", email)
        put("avatar_url", avatarUrl)
        put("department", department)
        put("designation", designation)
        put("cabin_location", cabinLocation)
        maxTeams?.let { put("max_teams", it) }
        put("active_teams_count", activeTeamsCount)
        put("is_available", isAvailable)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): FacultyMember {
            return FacultyMember(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                fullName = json["full_name"]?.jsonPrimitive?.contentOrNull ?: "Faculty Member",
                email = json["email"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                avatarUrl = json["avatar_url"]?.jsonPrimitive?.contentOrNull,
                department = json["department"]?.jsonPrimitive?.contentOrNull ?: "Computer Engineering",
                designation = json["designation"]?.jsonPrimitive?.contentOrNull ?: "Assistant Professor",
                cabinLocation = json["cabin_location"]?.jsonPrimitive?.contentOrNull,
                maxTeams = json["max_teams"]?.jsonPrimitive?.intOrNull,
                activeTeamsCount = json["active_teams_count"]?.jsonPrimitive?.intOrNull ?: 0,
                isAvailable = json["is_available"]?.jsonPrimitive?.booleanOrNull ?: true
            )
        }
    }
}
