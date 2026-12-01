package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class Department(
    val id: String = "",
    val code: String,
    val name: String,
    val description: String? = null,
    val isActive: Boolean = true,
    val studentCount: Int = 0,
    val facultyCount: Int = 0,
    val createdAt: String? = null
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("code", code)
        put("name", name)
        put("description", description)
        put("is_active", isActive)
        put("student_count", studentCount)
        put("faculty_count", facultyCount)
        put("created_at", createdAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): Department {
            return Department(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                code = json["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                name = json["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                description = json["description"]?.jsonPrimitive?.contentOrNull,
                isActive = json["is_active"]?.jsonPrimitive?.booleanOrNull ?: true,
                studentCount = json["student_count"]?.jsonPrimitive?.intOrNull ?: 0,
                facultyCount = json["faculty_count"]?.jsonPrimitive?.intOrNull ?: 0,
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
