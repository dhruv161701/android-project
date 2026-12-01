package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class Team(
    val id: String,
    val name: String,
    val leaderId: String,
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("name", name)
        put("leader_id", leaderId)
        put("created_at", createdAt)
        put("updated_at", updatedAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): Team {
            return Team(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                name = json["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                leaderId = json["leader_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull,
                updatedAt = json["updated_at"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
