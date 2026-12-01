package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class GuideRequest(
    val id: String,
    val teamId: String,
    val teamName: String = "",
    val projectTitle: String = "",
    val projectDescription: String = "",
    val leaderId: String = "",
    val leaderName: String = "Team Leader",
    val leaderEmail: String = "",
    val membersCount: Int = 1,
    val facultyId: String,
    val facultyName: String = "Faculty Member",
    val facultyEmail: String = "",
    val facultyDepartment: String = "Computer Engineering",
    val facultyDesignation: String = "Assistant Professor",
    val senderId: String = "",
    val status: GuideRequestStatus = GuideRequestStatus.PENDING,
    val message: String? = null,
    val rejectionRemarks: String? = null,
    val createdAt: String = "",
    val updatedAt: String = ""
) {
    val isPending: Boolean get() = status == GuideRequestStatus.PENDING
    val isAccepted: Boolean get() = status == GuideRequestStatus.ACCEPTED
    val isRejected: Boolean get() = status == GuideRequestStatus.REJECTED
    val isCancelled: Boolean get() = status == GuideRequestStatus.CANCELLED

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("team_id", teamId)
        put("team_name", teamName)
        put("project_title", projectTitle)
        put("project_description", projectDescription)
        put("leader_id", leaderId)
        put("leader_name", leaderName)
        put("leader_email", leaderEmail)
        put("members_count", membersCount)
        put("faculty_id", facultyId)
        put("faculty_name", facultyName)
        put("faculty_email", facultyEmail)
        put("faculty_department", facultyDepartment)
        put("faculty_designation", facultyDesignation)
        put("sender_id", senderId)
        put("status", status.technicalName)
        put("message", message)
        put("rejection_remarks", rejectionRemarks)
        put("created_at", createdAt)
        put("updated_at", updatedAt)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): GuideRequest {
            return GuideRequest(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamId = json["team_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teamName = json["team_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                projectTitle = json["project_title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                projectDescription = json["project_description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                leaderId = json["leader_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                leaderName = json["leader_name"]?.jsonPrimitive?.contentOrNull ?: "Team Leader",
                leaderEmail = json["leader_email"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                membersCount = json["members_count"]?.jsonPrimitive?.intOrNull ?: 1,
                facultyId = json["faculty_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                facultyName = json["faculty_name"]?.jsonPrimitive?.contentOrNull ?: "Faculty Member",
                facultyEmail = json["faculty_email"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                facultyDepartment = json["faculty_department"]?.jsonPrimitive?.contentOrNull ?: "Computer Engineering",
                facultyDesignation = json["faculty_designation"]?.jsonPrimitive?.contentOrNull ?: "Assistant Professor",
                senderId = json["sender_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                status = GuideRequestStatus.fromTechnicalName(json["status"]?.jsonPrimitive?.contentOrNull),
                message = json["message"]?.jsonPrimitive?.contentOrNull,
                rejectionRemarks = json["rejection_remarks"]?.jsonPrimitive?.contentOrNull,
                createdAt = json["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                updatedAt = json["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }
    }
}
