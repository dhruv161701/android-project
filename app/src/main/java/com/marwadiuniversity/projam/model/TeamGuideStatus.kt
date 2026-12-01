package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class TeamGuideStatus(
    val teamId: String,
    val assignedGuide: FacultyMember? = null,
    val activeRequest: GuideRequest? = null,
    val isLeader: Boolean = false
) {
    val hasAssignedGuide: Boolean get() = assignedGuide != null
    val hasPendingRequest: Boolean get() = activeRequest?.isPending == true
    val canRequestGuide: Boolean get() = isLeader && !hasAssignedGuide && !hasPendingRequest

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("team_id", teamId)
        assignedGuide?.let { put("assigned_guide", it.toJsonObject()) }
        activeRequest?.let { put("active_request", it.toJsonObject()) }
        put("is_leader", isLeader)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): TeamGuideStatus {
            val assignedGuideJson = json["assigned_guide"] as? JsonObject
            val activeRequestJson = json["active_request"] as? JsonObject

            return TeamGuideStatus(
                teamId = json["team_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                assignedGuide = assignedGuideJson?.let { FacultyMember.fromJsonObject(it) },
                activeRequest = activeRequestJson?.let { GuideRequest.fromJsonObject(it) },
                isLeader = json["is_leader"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }
    }
}
