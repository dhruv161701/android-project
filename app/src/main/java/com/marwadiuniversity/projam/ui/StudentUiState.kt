package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.EligibleStudent
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.TeamInvitation
import com.marwadiuniversity.projam.model.UserProfile

sealed interface StudentDashboardUiState {
    data object Loading : StudentDashboardUiState
    data class NoTeam(
        val student: UserProfile,
        val pendingInvitationsCount: Int = 0
    ) : StudentDashboardUiState

    data class HasTeam(
        val student: UserProfile,
        val teamDetails: StudentTeamDetails,
        val pendingInvitationsCount: Int = 0
    ) : StudentDashboardUiState

    data class Error(val student: UserProfile?, val message: String) : StudentDashboardUiState
}

sealed interface CreateTeamUiState {
    data object Idle : CreateTeamUiState
    data object Loading : CreateTeamUiState
    data class Success(val teamDetails: StudentTeamDetails) : CreateTeamUiState
    data class Error(val message: String) : CreateTeamUiState
}

sealed interface InviteMembersUiState {
    data object Idle : InviteMembersUiState
    data class Searching(val query: String) : InviteMembersUiState
    data class Results(val query: String, val students: List<EligibleStudent>) : InviteMembersUiState
    data class Empty(val query: String) : InviteMembersUiState
    data class Error(val message: String) : InviteMembersUiState
}

sealed interface SendInviteUiState {
    data object Idle : SendInviteUiState
    data class Sending(val studentId: String) : SendInviteUiState
    data class Success(val studentName: String) : SendInviteUiState
    data class Error(val message: String) : SendInviteUiState
}

sealed interface InvitationsUiState {
    data object Loading : InvitationsUiState
    data class Success(val invitations: List<TeamInvitation>) : InvitationsUiState
    data object Empty : InvitationsUiState
    data class Error(val message: String) : InvitationsUiState
}

sealed interface MemberActionUiState {
    data object Idle : MemberActionUiState
    data class Loading(val action: String) : MemberActionUiState
    data class Success(val message: String) : MemberActionUiState
    data class Error(val message: String) : MemberActionUiState
}
