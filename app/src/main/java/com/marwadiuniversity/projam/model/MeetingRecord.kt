package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MeetingRecord(
    val id: String,
    val teamId: String,
    val projectId: String? = null,
    val facultyId: String,
    val facultyName: String = "Faculty Guide",
    val facultyAvatarUrl: String? = null,
    val meetingDate: String, // ISO 8601 string
    val notes: String,
    val createdAt: String = "",
    val updatedAt: String = ""
) {
    val formattedDate: String
        get() {
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val cleaned = meetingDate.take(19)
                val date = inputFormat.parse(cleaned) ?: Date()
                val outputFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).apply {
                    timeZone = TimeZone.getDefault()
                }
                outputFormat.format(date)
            } catch (_: Exception) {
                meetingDate.take(10)
            }
        }

    val formattedTime: String
        get() {
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val cleaned = meetingDate.take(19)
                val date = inputFormat.parse(cleaned) ?: Date()
                val outputFormat = SimpleDateFormat("hh:mm a", Locale.getDefault()).apply {
                    timeZone = TimeZone.getDefault()
                }
                outputFormat.format(date)
            } catch (_: Exception) {
                ""
            }
        }

    val formattedDateTime: String
        get() {
            val d = formattedDate
            val t = formattedTime
            return if (t.isNotEmpty()) "$d • $t" else d
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("team_id", teamId)
        projectId?.let { put("project_id", it) }
        put("faculty_id", facultyId)
        put("faculty_name", facultyName)
        put("faculty_avatar_url", facultyAvatarUrl)
        put("meeting_date", meetingDate)
        put("notes", notes)
        put("created_at", createdAt)
        put("updated_at", updatedAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): MeetingRecord {
            return MeetingRecord(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamId = json["team_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                projectId = json["project_id"]?.jsonPrimitive?.contentOrNull,
                facultyId = json["faculty_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                facultyName = json["faculty_name"]?.jsonPrimitive?.contentOrNull ?: "Faculty Guide",
                facultyAvatarUrl = json["faculty_avatar_url"]?.jsonPrimitive?.contentOrNull,
                meetingDate = json["meeting_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                notes = json["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                updatedAt = json["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }
    }
}
