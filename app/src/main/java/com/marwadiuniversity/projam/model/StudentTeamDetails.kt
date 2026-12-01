package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class StudentTeamDetails(
    val team: Team,
    val project: Project,
    val members: List<TeamMember> = emptyList(),
    val isLeader: Boolean = false,
    val invitations: List<TeamInvitation> = emptyList()
) {
    fun toJsonString(): String {
        val root = buildJsonObject {
            put("team", team.toJsonObject())
            put("project", project.toJsonObject())
            put("members", buildJsonArray {
                members.forEach { add(it.toJsonObject()) }
            })
            put("is_leader", isLeader)
            put("invitations", buildJsonArray {
                invitations.forEach { add(it.toJsonObject()) }
            })
        }
        return root.toString()
    }

    companion object {
        fun fromJsonString(jsonStr: String): StudentTeamDetails {
            val root = Json.parseToJsonElement(jsonStr).jsonObject
            val teamObj = root["team"]?.jsonObject ?: JsonObject(emptyMap())
            val projectObj = root["project"]?.jsonObject ?: JsonObject(emptyMap())
            val membersArray = root["members"]?.jsonArray
            val invitationsArray = root["invitations"]?.jsonArray

            val membersList = membersArray?.mapNotNull { el ->
                (el as? JsonObject)?.let { TeamMember.fromJsonObject(it) }
            } ?: emptyList()

            val invitationsList = invitationsArray?.mapNotNull { el ->
                (el as? JsonObject)?.let { TeamInvitation.fromJsonObject(it) }
            } ?: emptyList()

            val isLeader = root["is_leader"]?.jsonPrimitive?.booleanOrNull ?: false

            return StudentTeamDetails(
                team = Team.fromJsonObject(teamObj),
                project = Project.fromJsonObject(projectObj),
                members = membersList,
                isLeader = isLeader,
                invitations = invitationsList
            )
        }
    }
}
