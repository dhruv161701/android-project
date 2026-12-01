package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PanelFacultyMember(
    val id: String = "",
    @SerialName("faculty_id")
    val facultyId: String,
    @SerialName("faculty_name")
    val facultyName: String,
    @SerialName("faculty_email")
    val facultyEmail: String,
    val designation: String? = null,
    val department: String? = null,
    val role: String = "reviewer",
    @SerialName("is_eligible")
    val isEligible: Boolean = true
) {
    val isChair: Boolean
        get() = role.equals("chair", ignoreCase = true)
}

@Serializable
data class ReviewPanel(
    val id: String,
    @SerialName("review_round_id")
    val reviewRoundId: String,
    val name: String,
    val description: String? = null,
    @SerialName("faculty_members")
    val facultyMembers: List<PanelFacultyMember> = emptyList(),
    @SerialName("assigned_teams_count")
    val assignedTeamsCount: Int = 0,
    @SerialName("created_at")
    val createdAt: String? = null
)
