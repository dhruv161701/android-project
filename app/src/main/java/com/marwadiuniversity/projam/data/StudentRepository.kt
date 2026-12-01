package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.EligibleStudent
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.TeamInvitation
import kotlinx.coroutines.flow.Flow

interface StudentRepository {
    suspend fun getMyTeamDetails(): Result<StudentTeamDetails?>

    suspend fun createTeamAndProject(
        teamName: String,
        projectTitle: String,
        projectDescription: String
    ): Result<StudentTeamDetails>

    suspend fun searchEligibleStudents(query: String, teamId: String): Result<List<EligibleStudent>>

    suspend fun sendTeamInvitation(
        teamId: String,
        recipientId: String,
        recipientEmail: String? = null,
        recipientName: String? = null
    ): Result<TeamInvitation>

    suspend fun getMyReceivedInvitations(): Result<List<TeamInvitation>>

    suspend fun getTeamSentInvitations(teamId: String): Result<List<TeamInvitation>>

    suspend fun acceptTeamInvitation(invitationId: String): Result<StudentTeamDetails>

    suspend fun rejectTeamInvitation(invitationId: String): Result<Unit>

    suspend fun removeTeamMember(teamId: String, memberUserId: String): Result<StudentTeamDetails>

    suspend fun leaveTeam(teamId: String): Result<Unit>

    fun observeRealtimeEvents(): Flow<String>
}
