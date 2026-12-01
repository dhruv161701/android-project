package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Locale

data class AcademicPeriod(
    val id: String = "",
    val departmentId: String? = null,
    val name: String,
    val code: String,
    val startDate: String, // YYYY-MM-DD
    val endDate: String,   // YYYY-MM-DD
    val isActive: Boolean = false,
    val teamsCount: Int = 0,
    val projectsCount: Int = 0,
    val createdAt: String? = null
) {
    val dateRangeFormatted: String
        get() {
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val displayFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                val sDate = inputFormat.parse(startDate)
                val eDate = inputFormat.parse(endDate)
                if (sDate != null && eDate != null) {
                    "${displayFormat.format(sDate)} – ${displayFormat.format(eDate)}"
                } else {
                    "$startDate to $endDate"
                }
            } catch (_: Exception) {
                "$startDate to $endDate"
            }
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("department_id", departmentId)
        put("name", name)
        put("code", code)
        put("start_date", startDate)
        put("end_date", endDate)
        put("is_active", isActive)
        put("teams_count", teamsCount)
        put("projects_count", projectsCount)
        put("created_at", createdAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): AcademicPeriod {
            return AcademicPeriod(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                departmentId = json["department_id"]?.jsonPrimitive?.contentOrNull,
                name = json["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                code = json["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                startDate = json["start_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                endDate = json["end_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                isActive = json["is_active"]?.jsonPrimitive?.booleanOrNull ?: false,
                teamsCount = json["teams_count"]?.jsonPrimitive?.intOrNull ?: 0,
                projectsCount = json["projects_count"]?.jsonPrimitive?.intOrNull ?: 0,
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
