package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class UserDirectoryItem(
    val id: String,
    val name: String,
    val email: String,
    val role: String, // student, guide_faculty, review_panel, hod
    val department: String = "General",
    val avatarUrl: String? = null,
    val isProfileConfirmed: Boolean = true,
    val activeTeamName: String? = null,
    val createdAt: String? = null
) {
    val roleDisplayName: String
        get() = when (role.lowercase()) {
            "student" -> "Student"
            "faculty", "guide_faculty" -> "Faculty Guide"
            "review_panel" -> "Review Panel"
            "hod" -> "Head of Department"
            else -> role.replace("_", " ").replaceFirstChar { it.uppercase() }
        }

    val formattedJoinedDate: String
        get() {
            if (createdAt.isNullOrBlank()) return ""
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val cleanTimestamp = createdAt.substringBefore(".")
                val date = inputFormat.parse(cleanTimestamp) ?: Date()
                val outputFormat = SimpleDateFormat("MMM yyyy", Locale.getDefault())
                outputFormat.format(date)
            } catch (_: Exception) {
                ""
            }
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("name", name)
        put("email", email)
        put("role", role)
        put("department", department)
        put("avatar_url", avatarUrl)
        put("is_profile_confirmed", isProfileConfirmed)
        put("active_team_name", activeTeamName)
        put("created_at", createdAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): UserDirectoryItem {
            return UserDirectoryItem(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                name = json["name"]?.jsonPrimitive?.contentOrNull ?: "User",
                email = json["email"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                role = json["role"]?.jsonPrimitive?.contentOrNull ?: "student",
                department = json["department"]?.jsonPrimitive?.contentOrNull ?: "General",
                avatarUrl = json["avatar_url"]?.jsonPrimitive?.contentOrNull,
                isProfileConfirmed = json["is_profile_confirmed"]?.jsonPrimitive?.booleanOrNull ?: true,
                activeTeamName = json["active_team_name"]?.jsonPrimitive?.contentOrNull,
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
