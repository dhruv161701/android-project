package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.data.StudentRepository
import com.marwadiuniversity.projam.data.StudentRepositoryImpl
import com.marwadiuniversity.projam.model.EligibleStudent
import com.marwadiuniversity.projam.model.TeamInvitation
import com.marwadiuniversity.projam.model.TeamMember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class StudentViewModel(
    private val authRepository: AuthRepository,
    private val studentRepository: StudentRepository
) : ViewModel() {

    private val _dashboardState = MutableStateFlow<StudentDashboardUiState>(StudentDashboardUiState.Loading)
    val dashboardState: StateFlow<StudentDashboardUiState> = _dashboardState.asStateFlow()

    private val _createTeamState = MutableStateFlow<CreateTeamUiState>(CreateTeamUiState.Idle)
    val createTeamState: StateFlow<CreateTeamUiState> = _createTeamState.asStateFlow()

    private val _inviteMembersState = MutableStateFlow<InviteMembersUiState>(InviteMembersUiState.Idle)
    val inviteMembersState: StateFlow<InviteMembersUiState> = _inviteMembersState.asStateFlow()

    private val _sendInviteState = MutableStateFlow<SendInviteUiState>(SendInviteUiState.Idle)
    val sendInviteState: StateFlow<SendInviteUiState> = _sendInviteState.asStateFlow()

    private val _invitationsState = MutableStateFlow<InvitationsUiState>(InvitationsUiState.Loading)
    val invitationsState: StateFlow<InvitationsUiState> = _invitationsState.asStateFlow()

    private val _memberActionState = MutableStateFlow<MemberActionUiState>(MemberActionUiState.Idle)
    val memberActionState: StateFlow<MemberActionUiState> = _memberActionState.asStateFlow()

    init {
        loadDashboard()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            studentRepository.observeRealtimeEvents().collectLatest { event ->
                // Automatically refresh relevant screens on real-time events
                when (event) {
                    "invitation_changed", "invitation_sent", "invitation_accepted", "invitation_rejected" -> {
                        loadDashboard()
                        loadReceivedInvitations()
                    }
                    "team_member_changed", "member_removed", "member_left", "team_created" -> {
                        loadDashboard()
                    }
                }
            }
        }
    }

    fun loadDashboard() {
        val user = authRepository.getCurrentUserProfile()
        if (user == null) {
            _dashboardState.value = StudentDashboardUiState.Error(null, "User session not found.")
            return
        }

        viewModelScope.launch {
            val teamResult = studentRepository.getMyTeamDetails()
            val invResult = studentRepository.getMyReceivedInvitations()
            val pendingCount = invResult.getOrNull()?.count { it.isPending } ?: 0

            teamResult.onSuccess { teamDetails ->
                _dashboardState.value = if (teamDetails != null) {
                    StudentDashboardUiState.HasTeam(user, teamDetails, pendingCount)
                } else {
                    StudentDashboardUiState.NoTeam(user, pendingCount)
                }
            }.onFailure { error ->
                _dashboardState.value = StudentDashboardUiState.Error(
                    user,
                    error.localizedMessage ?: "Failed to load team data."
                )
            }
        }
    }

    fun createTeam(teamName: String, projectTitle: String, projectDescription: String) {
        if (_createTeamState.value is CreateTeamUiState.Loading) {
            return
        }

        val trimmedName = teamName.trim()
        val trimmedTitle = projectTitle.trim()
        val trimmedDesc = projectDescription.trim()

        if (trimmedName.isBlank()) {
            _createTeamState.value = CreateTeamUiState.Error("Team name cannot be empty.")
            return
        }
        if (trimmedTitle.isBlank()) {
            _createTeamState.value = CreateTeamUiState.Error("Project title cannot be empty.")
            return
        }
        if (trimmedDesc.isBlank()) {
            _createTeamState.value = CreateTeamUiState.Error("Project description cannot be empty.")
            return
        }

        _createTeamState.value = CreateTeamUiState.Loading

        viewModelScope.launch {
            val result = studentRepository.createTeamAndProject(
                teamName = trimmedName,
                projectTitle = trimmedTitle,
                projectDescription = trimmedDesc
            )
            result.onSuccess { teamDetails ->
                _createTeamState.value = CreateTeamUiState.Success(teamDetails)
                val user = authRepository.getCurrentUserProfile()
                if (user != null) {
                    _dashboardState.value = StudentDashboardUiState.HasTeam(user, teamDetails)
                }
            }.onFailure { error ->
                _createTeamState.value = CreateTeamUiState.Error(
                    error.localizedMessage ?: "Failed to create team. Please try again."
                )
            }
        }
    }

    fun resetCreateTeamState() {
        _createTeamState.value = CreateTeamUiState.Idle
    }

    fun searchStudents(query: String, teamId: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _inviteMembersState.value = InviteMembersUiState.Idle
            return
        }

        _inviteMembersState.value = InviteMembersUiState.Searching(trimmed)

        viewModelScope.launch {
            val result = studentRepository.searchEligibleStudents(trimmed, teamId)
            result.onSuccess { students ->
                _inviteMembersState.value = if (students.isEmpty()) {
                    InviteMembersUiState.Empty(trimmed)
                } else {
                    InviteMembersUiState.Results(trimmed, students)
                }
            }.onFailure { error ->
                _inviteMembersState.value = InviteMembersUiState.Error(
                    error.localizedMessage ?: "Failed to search students."
                )
            }
        }
    }

    fun sendInvitation(teamId: String, student: EligibleStudent) {
        if (_sendInviteState.value is SendInviteUiState.Sending) return

        _sendInviteState.value = SendInviteUiState.Sending(student.id)

        viewModelScope.launch {
            val result = studentRepository.sendTeamInvitation(
                teamId = teamId,
                recipientId = student.id,
                recipientEmail = student.email,
                recipientName = student.fullName
            )
            result.onSuccess {
                _sendInviteState.value = SendInviteUiState.Success(student.fullName)
                // Refresh search results to show as pending
                val current = _inviteMembersState.value
                if (current is InviteMembersUiState.Results) {
                    val updated = current.students.map {
                        if (it.id == student.id) it.copy(isInvitedToTeam = true) else it
                    }
                    _inviteMembersState.value = InviteMembersUiState.Results(current.query, updated)
                }
                loadDashboard()
            }.onFailure { error ->
                _sendInviteState.value = SendInviteUiState.Error(
                    error.localizedMessage ?: "Failed to send invitation."
                )
            }
        }
    }

    fun resetSendInviteState() {
        _sendInviteState.value = SendInviteUiState.Idle
    }

    fun loadReceivedInvitations() {
        _invitationsState.value = InvitationsUiState.Loading

        viewModelScope.launch {
            val result = studentRepository.getMyReceivedInvitations()
            result.onSuccess { list ->
                _invitationsState.value = if (list.isEmpty()) {
                    InvitationsUiState.Empty
                } else {
                    InvitationsUiState.Success(list)
                }
            }.onFailure { error ->
                _invitationsState.value = InvitationsUiState.Error(
                    error.localizedMessage ?: "Failed to load invitations."
                )
            }
        }
    }

    fun acceptInvitation(invitation: TeamInvitation) {
        _memberActionState.value = MemberActionUiState.Loading("Accepting invitation...")

        viewModelScope.launch {
            val result = studentRepository.acceptTeamInvitation(invitation.id)
            result.onSuccess { details ->
                _memberActionState.value = MemberActionUiState.Success("Joined ${details.team.name} successfully!")
                val user = authRepository.getCurrentUserProfile()
                if (user != null) {
                    _dashboardState.value = StudentDashboardUiState.HasTeam(user, details)
                }
                loadReceivedInvitations()
            }.onFailure { error ->
                _memberActionState.value = MemberActionUiState.Error(
                    error.localizedMessage ?: "Failed to accept invitation."
                )
            }
        }
    }

    fun rejectInvitation(invitation: TeamInvitation) {
        _memberActionState.value = MemberActionUiState.Loading("Rejecting invitation...")

        viewModelScope.launch {
            val result = studentRepository.rejectTeamInvitation(invitation.id)
            result.onSuccess {
                _memberActionState.value = MemberActionUiState.Success("Invitation rejected.")
                loadReceivedInvitations()
                loadDashboard()
            }.onFailure { error ->
                _memberActionState.value = MemberActionUiState.Error(
                    error.localizedMessage ?: "Failed to reject invitation."
                )
            }
        }
    }

    fun removeMember(teamId: String, member: TeamMember) {
        _memberActionState.value = MemberActionUiState.Loading("Removing ${member.fullName}...")

        viewModelScope.launch {
            val result = studentRepository.removeTeamMember(teamId, member.userId)
            result.onSuccess { updatedDetails ->
                _memberActionState.value = MemberActionUiState.Success("${member.fullName} removed from team.")
                val user = authRepository.getCurrentUserProfile()
                if (user != null) {
                    _dashboardState.value = StudentDashboardUiState.HasTeam(user, updatedDetails)
                }
            }.onFailure { error ->
                _memberActionState.value = MemberActionUiState.Error(
                    error.localizedMessage ?: "Failed to remove member."
                )
            }
        }
    }

    fun leaveTeam(teamId: String) {
        _memberActionState.value = MemberActionUiState.Loading("Leaving team...")

        viewModelScope.launch {
            val result = studentRepository.leaveTeam(teamId)
            result.onSuccess {
                _memberActionState.value = MemberActionUiState.Success("You have left the team.")
                val user = authRepository.getCurrentUserProfile()
                if (user != null) {
                    _dashboardState.value = StudentDashboardUiState.NoTeam(user)
                }
            }.onFailure { error ->
                _memberActionState.value = MemberActionUiState.Error(
                    error.localizedMessage ?: "Failed to leave team."
                )
            }
        }
    }

    fun resetMemberActionState() {
        _memberActionState.value = MemberActionUiState.Idle
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(StudentViewModel::class.java)) {
                return StudentViewModel(
                    authRepository = AuthRepositoryImpl.getInstance(context),
                    studentRepository = StudentRepositoryImpl.getInstance(context)
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
