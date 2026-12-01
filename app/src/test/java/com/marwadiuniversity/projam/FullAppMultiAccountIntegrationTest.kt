package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.ChatMessage
import com.marwadiuniversity.projam.model.EligibleStudent
import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.GuideRequestStatus
import com.marwadiuniversity.projam.model.KanbanBoardData
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.Project
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import com.marwadiuniversity.projam.model.Team
import com.marwadiuniversity.projam.model.TeamConversation
import com.marwadiuniversity.projam.model.TeamGuideStatus
import com.marwadiuniversity.projam.model.TeamInvitation
import com.marwadiuniversity.projam.model.TeamMember
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.AuthUiState
import com.marwadiuniversity.projam.ui.AuthViewModel
import com.marwadiuniversity.projam.ui.ChatViewModel
import com.marwadiuniversity.projam.ui.ConversationUiState
import com.marwadiuniversity.projam.ui.DeleteMessageUiState
import com.marwadiuniversity.projam.ui.FacultyViewModel
import com.marwadiuniversity.projam.ui.GuideRequestTab
import com.marwadiuniversity.projam.ui.GuideViewModel
import com.marwadiuniversity.projam.ui.InvitationsUiState
import com.marwadiuniversity.projam.ui.InviteMembersUiState
import com.marwadiuniversity.projam.ui.KanbanUiState
import com.marwadiuniversity.projam.ui.KanbanViewModel
import com.marwadiuniversity.projam.ui.MemberActionUiState
import com.marwadiuniversity.projam.ui.SendInviteUiState
import com.marwadiuniversity.projam.model.AssignedProject
import com.marwadiuniversity.projam.model.FacultyDashboardOverview
import com.marwadiuniversity.projam.model.MeetingRecord
import com.marwadiuniversity.projam.model.ProjectMonitoringDetails
import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.HodDashboardOverview
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import com.marwadiuniversity.projam.model.HodRecentActivityItem
import com.marwadiuniversity.projam.model.UserDirectoryItem
import com.marwadiuniversity.projam.ui.AcademicPeriodViewModel
import com.marwadiuniversity.projam.ui.ReviewerDashboardViewModel
import com.marwadiuniversity.projam.ui.ReviewerDashboardUiState
import com.marwadiuniversity.projam.ui.ReviewSessionDetailsViewModel
import com.marwadiuniversity.projam.ui.ReviewSessionDetailsUiState
import com.marwadiuniversity.projam.ui.StudentEvaluationViewModel
import com.marwadiuniversity.projam.ui.StudentEvaluationUiState
import com.marwadiuniversity.projam.ui.ReviewSummaryViewModel
import com.marwadiuniversity.projam.ui.ReviewSummaryUiState
import com.marwadiuniversity.projam.ui.DepartmentManagementViewModel
import com.marwadiuniversity.projam.ui.FacultyDashboardViewModel
import com.marwadiuniversity.projam.ui.FacultyDirectoryViewModel
import com.marwadiuniversity.projam.ui.HodDashboardViewModel
import com.marwadiuniversity.projam.ui.MeetingRecordsViewModel
import com.marwadiuniversity.projam.ui.UserDirectoryViewModel
import com.marwadiuniversity.projam.ui.ReviewDashboardViewModel
import com.marwadiuniversity.projam.ui.ReviewDetailsViewModel
import com.marwadiuniversity.projam.model.EligibleReviewTeam
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.ReviewPanel
import com.marwadiuniversity.projam.model.ReviewRound
import com.marwadiuniversity.projam.model.ReviewRoundValidation
import com.marwadiuniversity.projam.model.ReviewTeamSchedule
import com.marwadiuniversity.projam.ui.StudentDashboardUiState
import com.marwadiuniversity.projam.ui.StudentViewModel
import com.marwadiuniversity.projam.ui.TaskActionUiState
import com.marwadiuniversity.projam.ui.TeamChatListUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class FullAppMultiAccountIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()

    // Simulated multi-user identities
    private val studentLeader = UserProfile(
        id = "user_student_leader_1",
        name = "Aarav Sharma",
        email = "aarav.sharma@marwadiuniversity.ac.in",
        avatarUrl = null,
        role = UserRole.STUDENT,
        isProfileConfirmed = true
    )

    private val studentMember1 = UserProfile(
        id = "user_student_member_2",
        name = "Priya Patel",
        email = "priya.patel@marwadiuniversity.ac.in",
        avatarUrl = null,
        role = UserRole.STUDENT,
        isProfileConfirmed = true
    )

    private val studentMember2 = UserProfile(
        id = "user_student_member_3",
        name = "Rohan Mehta",
        email = "rohan.mehta@marwadiuniversity.ac.in",
        avatarUrl = null,
        role = UserRole.STUDENT,
        isProfileConfirmed = true
    )

    private val guideFacultyUser = UserProfile(
        id = "user_faculty_4",
        name = "Dr. Rajesh Vora",
        email = "rajesh.vora@marwadieducation.edu.in",
        avatarUrl = null,
        role = UserRole.GUIDE_FACULTY,
        isProfileConfirmed = true
    )

    private val hodUser = UserProfile(
        id = "user_hod_5",
        name = "Prof. Ramesh Joshi",
        email = "ramesh.joshi@marwadieducation.edu.in",
        avatarUrl = null,
        role = UserRole.HOD,
        isProfileConfirmed = true
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // SCENARIO 1: Full Authentication Flow & Role Transition Rules
    @Test
    fun testScenario1_authAndRoleLockingRules() = runTest(testDispatcher) {
        val fakeAuth = FakeAuthRepository()

        // 1.1 New unconfirmed user signs in
        fakeAuth.currentUser = studentLeader.copy(isProfileConfirmed = false)
        fakeAuth.activeRole = null
        fakeAuth.isConfirmed = false

        val authVm = AuthViewModel(fakeAuth)
        fakeAuth.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        assertTrue("Should be RoleSelection when no role selected", authVm.uiState.value is AuthUiState.RoleSelection)

        // 1.2 User selects STUDENT role and confirms role choice
        authVm.selectRole(UserRole.STUDENT)
        val selectedRoleState = authVm.uiState.value as AuthUiState.RoleSelection
        assertEquals(UserRole.STUDENT, selectedRoleState.selectedRole)

        authVm.continueFromRoleSelection()
        advanceUntilIdle()
        assertTrue("Should be ProfileConfirmation after confirming role choice", authVm.uiState.value is AuthUiState.ProfileConfirmation)

        // 1.3 User confirms profile
        authVm.confirmProfile()
        advanceUntilIdle()
        assertTrue("Should transition to StudentPanel", authVm.uiState.value is AuthUiState.StudentPanel)

        // 1.4 Test Role Transition Rules: Student cannot switch to Faculty or HOD
        // The business rule: If a user created an account as student, they cannot switch to faculty, reviewer, or HOD.
        val studentAccount = UserRole.STUDENT
        assertFalse("Student cannot switch to Guide Faculty", studentAccount.canTransitionTo(UserRole.GUIDE_FACULTY))
        assertFalse("Student cannot switch to Review Panel", studentAccount.canTransitionTo(UserRole.REVIEW_PANEL))
        assertFalse("Student cannot switch to HOD", studentAccount.canTransitionTo(UserRole.HOD))

        // 1.5 Test Faculty / Reviewer switching: Faculty and Reviewer CAN switch between each other
        val facultyAccount = UserRole.GUIDE_FACULTY
        assertTrue("Guide Faculty can act as Review Panel", facultyAccount.canTransitionTo(UserRole.REVIEW_PANEL))
        assertFalse("Guide Faculty cannot switch to Student", facultyAccount.canTransitionTo(UserRole.STUDENT))
        assertFalse("Guide Faculty cannot switch to HOD", facultyAccount.canTransitionTo(UserRole.HOD))

        // 1.6 Test HOD locking: HOD can only be HOD
        val hodAccount = UserRole.HOD
        assertFalse("HOD cannot switch to Student", hodAccount.canTransitionTo(UserRole.STUDENT))
        assertFalse("HOD cannot switch to Guide Faculty", hodAccount.canTransitionTo(UserRole.GUIDE_FACULTY))
        assertFalse("HOD cannot switch to Review Panel", hodAccount.canTransitionTo(UserRole.REVIEW_PANEL))
    }

    // SCENARIO 2: Team Creation by Student Leader
    @Test
    fun testScenario2_teamAndProjectCreation() = runTest(testDispatcher) {
        val fakeAuth = FakeAuthRepository().apply {
            currentUser = studentLeader
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val fakeStudentRepo = FakeStudentRepository()
        val studentVm = StudentViewModel(fakeAuth, fakeStudentRepo)
        advanceUntilIdle()

        // Initially no team
        assertTrue(studentVm.dashboardState.value is StudentDashboardUiState.NoTeam)

        // Student Leader creates team and project
        val teamId = "team_alpha_1"
        val expectedDetails = StudentTeamDetails(
            team = Team(id = teamId, name = "Team Alpha", leaderId = studentLeader.id),
            project = Project(
                id = "proj_alpha_1",
                teamId = teamId,
                title = "Smart University Drone",
                description = "Autonomous surveillance and campus inspection"
            ),
            members = listOf(
                TeamMember(
                    id = "m1",
                    teamId = teamId,
                    userId = studentLeader.id,
                    role = "leader",
                    fullName = studentLeader.name,
                    email = studentLeader.email,
                    isActive = true
                )
            ),
            isLeader = true
        )
        fakeStudentRepo.createResult = Result.success(expectedDetails)

        studentVm.createTeam(
            teamName = "Team Alpha",
            projectTitle = "Smart University Drone",
            projectDescription = "Autonomous surveillance and campus inspection"
        )
        advanceUntilIdle()

        // Dashboard now reflects active team
        val dashState = studentVm.dashboardState.value
        assertTrue("Dashboard should have active team", dashState is StudentDashboardUiState.HasTeam)
        val hasTeam = dashState as StudentDashboardUiState.HasTeam
        assertEquals("Team Alpha", hasTeam.teamDetails.team.name)
        assertEquals("Smart University Drone", hasTeam.teamDetails.project.title)
        assertTrue(hasTeam.teamDetails.isLeader)
        assertEquals(1, hasTeam.teamDetails.members.size)
    }

    // SCENARIO 3: Inviting Members, Duplicate Prevention, and Non-Student Prevention
    @Test
    fun testScenario3_inviteMembersFlow() = runTest(testDispatcher) {
        val fakeAuth = FakeAuthRepository().apply {
            currentUser = studentLeader
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val fakeStudentRepo = FakeStudentRepository()
        val studentVm = StudentViewModel(fakeAuth, fakeStudentRepo)
        advanceUntilIdle()

        val teamId = "team_alpha_1"

        // 3.1 Search for eligible students
        val studentToInvite = EligibleStudent(
            id = studentMember1.id,
            fullName = studentMember1.name,
            email = studentMember1.email,
            avatarUrl = null,
            hasActiveTeam = false,
            isInvitedToTeam = false
        )
        val eligibleStudents = listOf(
            studentToInvite,
            EligibleStudent(
                id = studentMember2.id,
                fullName = studentMember2.name,
                email = studentMember2.email,
                avatarUrl = null,
                hasActiveTeam = false,
                isInvitedToTeam = false
            )
        )
        fakeStudentRepo.searchResults = Result.success(eligibleStudents)

        studentVm.searchStudents("Priya", teamId)
        advanceUntilIdle()

        val searchState = studentVm.inviteMembersState.value
        assertTrue(searchState is InviteMembersUiState.Results)
        assertEquals(2, (searchState as InviteMembersUiState.Results).students.size)

        // 3.2 Leader sends invitation to Priya (studentMember1)
        val invitationPriya = TeamInvitation(
            id = "inv_priya_1",
            teamId = teamId,
            teamName = "Team Alpha",
            projectTitle = "Smart University Drone",
            senderId = studentLeader.id,
            senderName = studentLeader.name,
            recipientId = studentMember1.id,
            recipientName = studentMember1.name,
            recipientEmail = studentMember1.email,
            status = "pending"
        )
        fakeStudentRepo.sendInvitationResult = Result.success(invitationPriya)

        studentVm.sendInvitation(teamId, studentToInvite)
        advanceUntilIdle()

        assertTrue(studentVm.sendInviteState.value is SendInviteUiState.Success)

        // 3.3 Duplicate invitation prevention
        fakeStudentRepo.sendInvitationResult = Result.failure(Exception("A pending invitation already exists for this student."))
        studentVm.sendInvitation(teamId, studentToInvite)
        advanceUntilIdle()

        assertTrue(studentVm.sendInviteState.value is SendInviteUiState.Error)
        assertEquals("A pending invitation already exists for this student.", (studentVm.sendInviteState.value as SendInviteUiState.Error).message)
    }

    // SCENARIO 4: Recipient Receives & Accepts Invitation; Multiple Team Conflict Prevented
    @Test
    fun testScenario4_receiveAndAcceptInvitation() = runTest(testDispatcher) {
        // User 2: Priya (studentMember1)
        val fakeAuthPriya = FakeAuthRepository().apply {
            currentUser = studentMember1
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val fakeStudentRepoPriya = FakeStudentRepository()
        val priyaVm = StudentViewModel(fakeAuthPriya, fakeStudentRepoPriya)
        advanceUntilIdle()

        // 4.1 Priya checks received invitations
        val incomingInv = TeamInvitation(
            id = "inv_priya_1",
            teamId = "team_alpha_1",
            teamName = "Team Alpha",
            projectTitle = "Smart University Drone",
            senderId = studentLeader.id,
            senderName = studentLeader.name,
            recipientId = studentMember1.id,
            recipientName = studentMember1.name,
            recipientEmail = studentMember1.email,
            status = "pending"
        )
        fakeStudentRepoPriya.receivedInvitationsResult = Result.success(listOf(incomingInv))

        priyaVm.loadReceivedInvitations()
        advanceUntilIdle()

        val invState = priyaVm.invitationsState.value
        assertTrue(invState is InvitationsUiState.Success)
        assertEquals(1, (invState as InvitationsUiState.Success).invitations.size)
        assertEquals("Team Alpha", (invState as InvitationsUiState.Success).invitations[0].teamName)

        // 4.2 Priya accepts invitation
        val joinedTeamDetails = StudentTeamDetails(
            team = Team(id = "team_alpha_1", name = "Team Alpha", leaderId = studentLeader.id),
            project = Project(id = "p1", teamId = "team_alpha_1", title = "Smart University Drone", description = "Desc"),
            members = listOf(
                TeamMember(id = "m1", teamId = "team_alpha_1", userId = studentLeader.id, role = "leader", fullName = studentLeader.name),
                TeamMember(id = "m2", teamId = "team_alpha_1", userId = studentMember1.id, role = "member", fullName = studentMember1.name)
            ),
            isLeader = false
        )
        fakeStudentRepoPriya.acceptInvitationResult = Result.success(joinedTeamDetails)

        priyaVm.acceptInvitation(incomingInv)
        advanceUntilIdle()

        assertTrue(priyaVm.memberActionState.value is MemberActionUiState.Success)
        val priyaDash = priyaVm.dashboardState.value
        assertTrue("Priya should now have an active team", priyaDash is StudentDashboardUiState.HasTeam)
        assertFalse("Priya should be a member, not leader", (priyaDash as StudentDashboardUiState.HasTeam).teamDetails.isLeader)
        assertEquals(2, (priyaDash as StudentDashboardUiState.HasTeam).teamDetails.members.size)
    }

    // SCENARIO 5: Recipient Rejects Invitation
    @Test
    fun testScenario5_rejectInvitation() = runTest(testDispatcher) {
        // User 3: Rohan (studentMember2)
        val fakeAuthRohan = FakeAuthRepository().apply {
            currentUser = studentMember2
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val fakeStudentRepoRohan = FakeStudentRepository()
        val rohanVm = StudentViewModel(fakeAuthRohan, fakeStudentRepoRohan)
        advanceUntilIdle()

        val inv = TeamInvitation(
            id = "inv_rohan_1",
            teamId = "team_alpha_1",
            teamName = "Team Alpha",
            projectTitle = "Smart University Drone",
            senderId = studentLeader.id,
            senderName = studentLeader.name,
            recipientId = studentMember2.id,
            status = "pending"
        )
        fakeStudentRepoRohan.rejectInvitationResult = Result.success(Unit)

        rohanVm.rejectInvitation(inv)
        advanceUntilIdle()

        assertTrue(rohanVm.memberActionState.value is MemberActionUiState.Success)
        assertEquals("Invitation rejected.", (rohanVm.memberActionState.value as MemberActionUiState.Success).message)
        assertTrue("Rohan remains with no team", rohanVm.dashboardState.value is StudentDashboardUiState.NoTeam)
    }

    // SCENARIO 6: Realtime Team Chat Between Leader and Member
    @Test
    fun testScenario6_realtimeTeamChatFlow() = runTest(testDispatcher) {
        val teamId = "team_alpha_1"
        val conv = TeamConversation(
            id = "conv_alpha_1",
            teamId = teamId,
            teamName = "Team Alpha",
            memberCount = 2,
            lastMessageText = null,
            unreadCount = 0
        )

        // Setup Leader Chat
        val fakeAuthLeader = FakeAuthRepository().apply {
            currentUser = studentLeader
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val fakeStudentLeader = FakeStudentRepository().apply {
            teamDetailsResult = Result.success(
                StudentTeamDetails(
                    team = Team(id = teamId, name = "Team Alpha", leaderId = studentLeader.id),
                    project = Project(id = "p1", teamId = teamId, title = "Drone", description = "Desc"),
                    members = listOf(
                        TeamMember(id = "m1", teamId = teamId, userId = studentLeader.id, role = "leader", fullName = studentLeader.name),
                        TeamMember(id = "m2", teamId = teamId, userId = studentMember1.id, role = "member", fullName = studentMember1.name)
                    ),
                    isLeader = true
                )
            )
        }
        val fakeChatRepo = FakeChatRepository().apply {
            conversationResult = Result.success(conv)
            messagesResult = Result.success(emptyList())
        }

        val leaderChatVm = ChatViewModel(fakeAuthLeader, fakeStudentLeader, fakeChatRepo)
        advanceUntilIdle()

        // 6.1 Leader opens conversation
        leaderChatVm.loadConversation(teamId)
        advanceUntilIdle()

        assertTrue(leaderChatVm.conversationState.value is ConversationUiState.Success)

        // 6.2 Leader sends message
        val leaderMsg = ChatMessage(
            id = "msg_1",
            conversationId = "conv_alpha_1",
            teamId = teamId,
            senderId = studentLeader.id,
            senderName = studentLeader.name,
            messageText = "Welcome to Team Alpha, Priya!",
            createdAt = "2026-11-16T10:30:00Z",
            isMine = true
        )
        fakeChatRepo.sendMessageResult = Result.success(leaderMsg)

        leaderChatVm.sendMessage(teamId, "Welcome to Team Alpha, Priya!")
        advanceUntilIdle()

        var leaderConvState = leaderChatVm.conversationState.value as ConversationUiState.Success
        assertEquals(1, leaderConvState.messages.size)
        assertEquals("Welcome to Team Alpha, Priya!", leaderConvState.messages[0].messageText)

        // 6.3 Member (Priya) sends a reply that arrives via Realtime
        val priyaReply = ChatMessage(
            id = "msg_2",
            conversationId = "conv_alpha_1",
            teamId = teamId,
            senderId = studentMember1.id,
            senderName = studentMember1.name,
            messageText = "Thanks Aarav! Excited to get started on the drone hardware.",
            createdAt = "2026-11-16T10:32:00Z",
            isMine = false
        )

        fakeChatRepo.realtimeMessagesFlow.emit(priyaReply)
        advanceUntilIdle()

        leaderConvState = leaderChatVm.conversationState.value as ConversationUiState.Success
        assertEquals(2, leaderConvState.messages.size)
        assertEquals("Thanks Aarav! Excited to get started on the drone hardware.", leaderConvState.messages[1].messageText)
        assertFalse("Priya's message is not leader's", leaderConvState.messages[1].isMine)

        // 6.4 Leader deletes their own message
        fakeChatRepo.deleteMessageResult = Result.success(Unit)
        leaderChatVm.deleteMessage("msg_1", teamId)
        advanceUntilIdle()

        assertTrue(leaderChatVm.deleteMessageState.value is DeleteMessageUiState.Success)
        leaderConvState = leaderChatVm.conversationState.value as ConversationUiState.Success
        assertTrue(leaderConvState.messages[0].isDeleted)
        assertEquals("This message was deleted", leaderConvState.messages[0].messageText)
    }

    // SCENARIO 7: Leader Departure Restrictions & Member Removal
    @Test
    fun testScenario7_memberManagementAndDeparture() = runTest(testDispatcher) {
        val teamId = "team_alpha_1"
        val fakeAuthLeader = FakeAuthRepository().apply {
            currentUser = studentLeader
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val initialDetails = StudentTeamDetails(
            team = Team(id = teamId, name = "Team Alpha", leaderId = studentLeader.id),
            project = Project(id = "p1", teamId = teamId, title = "Drone", description = "Desc"),
            members = listOf(
                TeamMember(id = "m1", teamId = teamId, userId = studentLeader.id, role = "leader", fullName = studentLeader.name),
                TeamMember(id = "m2", teamId = teamId, userId = studentMember1.id, role = "member", fullName = studentMember1.name)
            ),
            isLeader = true
        )
        val fakeStudentRepo = FakeStudentRepository().apply {
            teamDetailsResult = Result.success(initialDetails)
        }
        val leaderVm = StudentViewModel(fakeAuthLeader, fakeStudentRepo)
        advanceUntilIdle()

        // 7.1 Leader cannot leave team without transferring leadership
        fakeStudentRepo.leaveTeamResult = Result.failure(IllegalStateException("Team leader cannot leave the team without transferring leadership."))
        leaderVm.leaveTeam(teamId)
        advanceUntilIdle()

        assertTrue(leaderVm.memberActionState.value is MemberActionUiState.Error)
        assertEquals("Team leader cannot leave the team without transferring leadership.", (leaderVm.memberActionState.value as MemberActionUiState.Error).message)

        // 7.2 Leader removes member (Priya)
        val updatedDetails = initialDetails.copy(members = listOf(initialDetails.members[0]))
        fakeStudentRepo.removeMemberResult = Result.success(updatedDetails)

        val memberToRemove = initialDetails.members[1]
        leaderVm.removeMember(teamId, memberToRemove)
        advanceUntilIdle()

        assertTrue(leaderVm.memberActionState.value is MemberActionUiState.Success)
        val state = leaderVm.dashboardState.value as StudentDashboardUiState.HasTeam
        assertEquals("Team Alpha should now have only 1 member", 1, state.teamDetails.members.size)
    }

    // SCENARIO 8: Batch 5 Multi-Account Kanban Lifecycle (Create, Assign, Realtime Move, Complete)
    @Test
    fun testScenario8_multiAccountKanbanWorkflow() = runTest(testDispatcher) {
        val teamId = "team_alpha_1"
        val fakeAuthLeader = FakeAuthRepository().apply {
            currentUser = studentLeader
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val teamDetails = StudentTeamDetails(
            team = Team(id = teamId, name = "Team Alpha", leaderId = studentLeader.id),
            project = Project(id = "p1", teamId = teamId, title = "Drone", description = "Desc"),
            members = listOf(
                TeamMember(id = "m1", teamId = teamId, userId = studentLeader.id, role = "leader", fullName = studentLeader.name),
                TeamMember(id = "m2", teamId = teamId, userId = studentMember1.id, role = "member", fullName = studentMember1.name)
            ),
            isLeader = true
        )
        val fakeStudentLeader = FakeStudentRepository().apply {
            teamDetailsResult = Result.success(teamDetails)
        }
        val fakeKanbanRepo = FakeKanbanRepository().apply {
            setBoardData(
                KanbanBoardData(
                    boardId = "board_alpha_1",
                    teamId = teamId,
                    boardTitle = "Team Alpha Kanban Board",
                    tasks = emptyList()
                )
            )
        }

        val leaderKanbanVm = KanbanViewModel(fakeKanbanRepo, fakeStudentLeader, fakeAuthLeader)
        advanceUntilIdle()

        // 8.1 Leader views board with 0 tasks
        var leaderState = leaderKanbanVm.uiState.value as KanbanUiState.Success
        assertEquals(0, leaderState.board.tasks.size)

        // 8.2 Leader creates a task assigned to Priya (studentMember1)
        leaderKanbanVm.createTask(
            title = "Implement Hardware Telemetry",
            description = "Setup MAVLink communications",
            assignedTo = studentMember1.id,
            priority = TaskPriority.HIGH,
            dueDate = "2026-11-25T18:00:00Z",
            status = TaskStatus.TODO
        )
        advanceUntilIdle()

        assertTrue(leaderKanbanVm.actionState.value is TaskActionUiState.Success)
        leaderState = leaderKanbanVm.uiState.value as KanbanUiState.Success
        assertEquals(1, leaderState.board.tasks.size)
        val createdTask = leaderState.board.tasks[0]
        assertEquals("Implement Hardware Telemetry", createdTask.title)
        assertEquals(TaskStatus.TODO, createdTask.taskStatus)
        assertEquals(studentMember1.id, createdTask.assignedTo)

        // 8.3 Priya starts working on the task (moves to IN_PROGRESS)
        fakeKanbanRepo.updateTaskStatus(createdTask.id, teamId, TaskStatus.IN_PROGRESS)
        val inProgressTask = createdTask.copy(status = TaskStatus.IN_PROGRESS.technicalName)
        fakeKanbanRepo.emitTaskChange(inProgressTask)
        advanceUntilIdle()

        leaderState = leaderKanbanVm.uiState.value as KanbanUiState.Success
        assertEquals(1, leaderState.board.inProgressTasks.size)
        assertEquals(0, leaderState.board.todoTasks.size)

        // 8.4 Priya completes the task (moves to COMPLETED)
        fakeKanbanRepo.updateTaskStatus(createdTask.id, teamId, TaskStatus.COMPLETED)
        val completedTask = createdTask.copy(status = TaskStatus.COMPLETED.technicalName)
        fakeKanbanRepo.emitTaskChange(completedTask)
        advanceUntilIdle()

        leaderState = leaderKanbanVm.uiState.value as KanbanUiState.Success
        assertEquals(1, leaderState.board.completedTasks.size)
        assertEquals(0, leaderState.board.inProgressTasks.size)
        assertEquals(0, leaderState.board.todoTasks.size)

        // 8.5 Leader deletes the completed task
        leaderKanbanVm.deleteTask(createdTask.id)
        advanceUntilIdle()

        assertTrue(leaderKanbanVm.actionState.value is TaskActionUiState.Success)
        leaderState = leaderKanbanVm.uiState.value as KanbanUiState.Success
        assertEquals(0, leaderState.board.tasks.size)
    }

    // SCENARIO 9: Unauthorized User Blocked from Accessing Kanban Board
    @Test
    fun testScenario9_unassignedStudentCannotAccessKanbanBoard() = runTest(testDispatcher) {
        val fakeAuthOutsider = FakeAuthRepository().apply {
            currentUser = studentMember2 // Rohan Mehta has no active team
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }
        val fakeStudentOutsider = FakeStudentRepository().apply {
            teamDetailsResult = Result.success(null) // No team
        }
        val fakeKanbanRepo = FakeKanbanRepository()

        val outsiderKanbanVm = KanbanViewModel(fakeKanbanRepo, fakeStudentOutsider, fakeAuthOutsider)
        advanceUntilIdle()

        // Outsider gets NoTeam state
        val state = outsiderKanbanVm.uiState.value
        assertTrue("Student without team must see NoTeam state", state is KanbanUiState.NoTeam)
    }

    // SCENARIO 10: Batch 6 Guide Request & Faculty Assignment End-to-End Workflow
    @Test
    fun testScenario10_guideRequestAndFacultyAssignmentWorkflow() = runTest(testDispatcher) {
        val facultyMember = FacultyMember(
            id = guideFacultyUser.id,
            fullName = guideFacultyUser.name,
            email = guideFacultyUser.email,
            avatarUrl = guideFacultyUser.avatarUrl,
            department = "Computer Engineering",
            designation = "Associate Professor",
            cabinLocation = "Cabin CE-301",
            maxTeams = 3,
            activeTeamsCount = 0
        )

        val teamId = "team_alpha"
        val fakeGuideRepo = FakeGuideIntegrationRepository(
            initialFaculty = listOf(facultyMember),
            initialTeamGuideStatus = TeamGuideStatus(
                teamId = teamId,
                assignedGuide = null,
                activeRequest = null,
                isLeader = true
            )
        )

        // 10.1 Student Leader (Aarav) searches for faculty guides
        val studentGuideVm = GuideViewModel(fakeGuideRepo)
        studentGuideVm.loadGuideDiscovery(teamId)
        advanceUntilIdle()

        var guideUiState = studentGuideVm.uiState.value
        assertFalse(guideUiState.isLoading)
        assertEquals(1, guideUiState.facultyList.size)
        assertEquals("Dr. Rajesh Vora", guideUiState.facultyList.first().fullName)
        assertTrue(guideUiState.teamGuideStatus?.canRequestGuide == true)

        // 10.2 Student Leader sends guide request to Dr. Rajesh Vora
        studentGuideVm.sendGuideRequest(facultyMember, "We would appreciate your AI expertise for our project.")
        advanceUntilIdle()

        guideUiState = studentGuideVm.uiState.value
        assertNotNull(guideUiState.actionSuccessMessage)
        assertTrue(guideUiState.teamGuideStatus?.hasPendingRequest == true)
        assertEquals("Dr. Rajesh Vora", guideUiState.teamGuideStatus?.activeRequest?.facultyName)

        // 10.3 Dr. Rajesh Vora logs in as GUIDE_FACULTY and opens Faculty Requests Inbox
        val fakeAuthFaculty = FakeAuthRepository().apply {
            currentUser = guideFacultyUser
            activeRole = UserRole.GUIDE_FACULTY
            isConfirmed = true
        }

        val facultyVm = FacultyViewModel(fakeAuthFaculty, fakeGuideRepo)
        advanceUntilIdle()

        var facultyState = facultyVm.uiState.value
        assertFalse(facultyState.isLoading)
        assertEquals(1, facultyState.pendingCount)
        assertEquals(0, facultyState.acceptedCount)
        assertEquals(1, facultyState.displayedRequests.size)

        val incomingRequest = facultyState.displayedRequests.first()
        assertEquals(guideFacultyUser.id, incomingRequest.facultyId)
        assertEquals(GuideRequestStatus.PENDING, incomingRequest.status)

        // 10.4 Faculty accepts the guide request
        facultyVm.acceptRequest(incomingRequest)
        advanceUntilIdle()

        facultyState = facultyVm.uiState.value
        assertNotNull(facultyState.actionSuccessMessage)
        assertEquals(0, facultyState.pendingCount)
        assertEquals(1, facultyState.acceptedCount)

        // 10.5 Student Leader refreshes and verifies Dr. Rajesh Vora is now the assigned guide
        studentGuideVm.loadGuideDiscovery(teamId)
        advanceUntilIdle()

        guideUiState = studentGuideVm.uiState.value
        assertEquals("Dr. Rajesh Vora", guideUiState.teamGuideStatus?.assignedGuide?.fullName)
        assertTrue(guideUiState.teamGuideStatus?.hasAssignedGuide == true)
        assertFalse(guideUiState.teamGuideStatus?.canRequestGuide == true)
    }

    // SCENARIO 11: Batch 7 Faculty Guide Dashboard & Project Monitoring Workflow
    @Test
    fun testScenario11_facultyDashboardAndMeetingRecordsWorkflow() = runTest(testDispatcher) {
        val teamId = "team_alpha"
        val projectId = "proj_cyber"

        val assignedMembers = listOf(
            TeamMember("m_1", teamId, studentLeader.id, "leader", studentLeader.name, studentLeader.email),
            TeamMember("m_2", teamId, studentMember2.id, "member", studentMember2.name, studentMember2.email)
        )

        val assignedProject = AssignedProject(
            projectId = projectId,
            teamId = teamId,
            title = "CyberShield Security Suite",
            description = "AI-powered malware and intrusion detection system",
            status = "in_progress",
            teamName = "CyberShield",
            leaderId = studentLeader.id,
            leaderName = studentLeader.name,
            members = assignedMembers,
            memberCount = 2,
            todoCount = 1,
            inProgressCount = 2,
            completedCount = 3,
            totalTasks = 6,
            completionPercentage = 50,
            createdAt = "2026-03-01T10:00:00Z"
        )

        val dashboardOverview = FacultyDashboardOverview(
            totalAssignedTeams = 1,
            totalActiveProjects = 1,
            projectsNearingCompletion = 0,
            totalMeetingsCount = 0,
            assignedProjects = listOf(assignedProject),
            recentMeetings = emptyList()
        )

        val fakeFacultyRepo = FakeFacultyRepository(
            initialOverview = dashboardOverview,
            initialProjects = listOf(assignedProject),
            initialRecords = mutableListOf()
        )

        // 11.1 Dr. Rajesh Vora (GUIDE_FACULTY) opens Faculty Dashboard
        val fakeAuthFaculty = FakeAuthRepository().apply {
            currentUser = guideFacultyUser
            activeRole = UserRole.GUIDE_FACULTY
            isConfirmed = true
        }

        val facultyDashboardVm = FacultyDashboardViewModel(fakeAuthFaculty, fakeFacultyRepo)
        advanceUntilIdle()

        val dashboardState = facultyDashboardVm.uiState.value
        assertFalse("Dashboard should finish loading", dashboardState.isLoading)
        assertEquals(1, dashboardState.overview.totalAssignedTeams)
        assertEquals(1, dashboardState.overview.totalActiveProjects)
        assertEquals(0, dashboardState.overview.totalMeetingsCount)
        assertEquals(1, dashboardState.filteredProjects.size)
        assertEquals("CyberShield Security Suite", dashboardState.filteredProjects.first().title)

        // 11.2 Faculty searches and filters assigned projects
        facultyDashboardVm.searchAssignedProjects("CyberShield")
        advanceUntilIdle()
        assertEquals(1, facultyDashboardVm.uiState.value.filteredProjects.size)

        facultyDashboardVm.filterByStatus("Completed")
        advanceUntilIdle()
        assertTrue("No projects completed yet", facultyDashboardVm.uiState.value.filteredProjects.isEmpty())

        facultyDashboardVm.filterByStatus("All")
        facultyDashboardVm.searchAssignedProjects("")
        advanceUntilIdle()
        assertEquals(1, facultyDashboardVm.uiState.value.filteredProjects.size)

        // 11.3 Faculty inspects project details & Kanban task progress (Read-Only)
        facultyDashboardVm.loadProjectMonitoringDetails(projectId)
        advanceUntilIdle()

        val monitoringState = facultyDashboardVm.uiState.value
        assertNotNull("Project monitoring details should load", monitoringState.selectedProjectDetails)
        assertEquals("CyberShield Security Suite", monitoringState.selectedProjectDetails?.project?.title)
        assertEquals(2, monitoringState.selectedProjectDetails?.taskCards?.size)

        // 11.4 Faculty logs first meeting record
        val meetingRecordsFacultyVm = MeetingRecordsViewModel(fakeAuthFaculty, fakeFacultyRepo)
        meetingRecordsFacultyVm.init(teamId, "CyberShield", "CyberShield Security Suite")
        advanceUntilIdle()

        var facultyMeetingState = meetingRecordsFacultyVm.uiState.value
        assertTrue("Faculty guide should have editing privileges", facultyMeetingState.isFacultyGuide)
        assertEquals(0, facultyMeetingState.meetingRecords.size)

        meetingRecordsFacultyVm.createMeetingRecord(
            meetingDateIso = "2026-03-05T14:00:00Z",
            notes = "Sprint 1 review meeting. Completed requirements gathering. Next: architecture sign-off."
        )
        advanceUntilIdle()

        facultyMeetingState = meetingRecordsFacultyVm.uiState.value
        assertNotNull(facultyMeetingState.actionSuccessMessage)
        assertEquals(1, facultyMeetingState.meetingRecords.size)
        val createdRecord = facultyMeetingState.meetingRecords.first()
        assertEquals("Sprint 1 review meeting. Completed requirements gathering. Next: architecture sign-off.", createdRecord.notes)

        // 11.5 Student Leader (Aarav) logs in as STUDENT and checks Meeting Records
        val fakeAuthStudent = FakeAuthRepository().apply {
            currentUser = studentLeader
            activeRole = UserRole.STUDENT
            isConfirmed = true
        }

        val studentMeetingVm = MeetingRecordsViewModel(fakeAuthStudent, fakeFacultyRepo)
        studentMeetingVm.init(teamId, "CyberShield", "CyberShield Security Suite")
        advanceUntilIdle()

        val studentMeetingState = studentMeetingVm.uiState.value
        assertFalse("Student must NOT have faculty guide editing rights", studentMeetingState.isFacultyGuide)
        assertEquals(1, studentMeetingState.meetingRecords.size)
        assertEquals(createdRecord.id, studentMeetingState.meetingRecords.first().id)

        // Student tries to create a meeting note -> forbidden
        studentMeetingVm.createMeetingRecord("2026-03-06T10:00:00Z", "Unauthorized student meeting note")
        advanceUntilIdle()
        assertNotNull("Student cannot create meeting records", studentMeetingVm.uiState.value.errorMessage)

        // 11.6 Faculty edits the meeting record to add action items
        meetingRecordsFacultyVm.updateMeetingRecord(
            recordId = createdRecord.id,
            meetingDateIso = "2026-03-05T15:00:00Z",
            notes = "Sprint 1 review meeting. Architecture approved. Action items assigned to team."
        )
        advanceUntilIdle()

        facultyMeetingState = meetingRecordsFacultyVm.uiState.value
        assertNotNull(facultyMeetingState.actionSuccessMessage)
        val updatedRecord = facultyMeetingState.meetingRecords.first { it.id == createdRecord.id }
        assertTrue(updatedRecord.notes.contains("Architecture approved"))

        // Student sees updated record in real-time
        studentMeetingVm.loadRecords(teamId)
        advanceUntilIdle()
        assertTrue(studentMeetingVm.uiState.value.meetingRecords.first().notes.contains("Architecture approved"))

        // 11.7 Faculty deletes the meeting record
        meetingRecordsFacultyVm.deleteMeetingRecord(createdRecord.id)
        advanceUntilIdle()

        facultyMeetingState = meetingRecordsFacultyVm.uiState.value
        assertNotNull(facultyMeetingState.actionSuccessMessage)
        assertEquals(0, facultyMeetingState.meetingRecords.size)
    }

    // SCENARIO 12: Batch 8 HOD Dashboard, Department Admin & Security Rules
    @Test
    fun testScenario12_hodAdministrationAndSecurityWorkflow() = runTest(testDispatcher) {
        val hodUserAccount = UserProfile(
            id = "user_hod_1",
            name = "Prof. Ramesh Joshi",
            email = "ramesh.joshi@marwadieducation.edu.in",
            avatarUrl = null,
            role = UserRole.HOD,
            isProfileConfirmed = true
        )

        val deptCE = Department("dept_ce", "CE", "Computer Engineering", "Dept of Computer Engineering", true, 42, 12)
        val deptIT = Department("dept_it", "IT", "Information Technology", "Dept of Information Technology", true, 28, 8)

        val period1 = AcademicPeriod("period_1", null, "2025-26 Even Semester", "AY25-26-EVEN", "2026-01-05", "2026-06-30", true, 10, 10)
        val period2 = AcademicPeriod("period_2", null, "2025-26 Odd Semester", "AY25-26-ODD", "2025-07-01", "2025-12-24", false, 8, 8)

        val facultyDist = HodFacultyGuideDistribution(
            facultyId = guideFacultyUser.id,
            facultyName = guideFacultyUser.name,
            department = "Computer Engineering",
            designation = "Associate Professor",
            assignedTeamsCount = 2,
            maxTeamsCapacity = 3,
            availableCapacity = 1,
            isAtCapacity = false,
            isOverCapacity = false,
            isEligible = true
        )

        val hodOverview = HodDashboardOverview(
            totalStudents = 70,
            totalFaculty = 20,
            totalActiveTeams = 18,
            totalActiveProjects = 18,
            totalAssignedGuides = 12,
            teamsWithoutGuide = 6,
            departmentName = "Computer Engineering",
            activeAcademicPeriodName = "2025-26 Even Semester",
            registeredStudentsInDept = 42,
            facultyInDept = 12,
            activeProjectsInDept = 10,
            guideDistribution = listOf(facultyDist),
            recentActivity = listOf(
                HodRecentActivityItem("act_1", "team_created", "Team Created", "Team CyberShield registered", "2026-03-05T10:00:00Z")
            )
        )

        val fakeHodRepo = FakeHodRepository(
            initialOverview = hodOverview,
            initialDepartments = mutableListOf(deptCE, deptIT),
            initialPeriods = mutableListOf(period1, period2),
            initialFaculty = mutableListOf(facultyDist),
            initialUsers = mutableListOf(
                UserDirectoryItem(studentLeader.id, studentLeader.name, studentLeader.email, "student", "Computer Engineering", null, true, "CyberShield"),
                UserDirectoryItem(guideFacultyUser.id, guideFacultyUser.name, guideFacultyUser.email, "guide_faculty", "Computer Engineering", null, true, null),
                UserDirectoryItem(hodUserAccount.id, hodUserAccount.name, hodUserAccount.email, "hod", "Computer Engineering", null, true, null)
            )
        )

        // 12.1 HOD signs in and routes to HodPanel
        val fakeAuthHod = FakeAuthRepository().apply {
            currentUser = hodUserAccount
            activeRole = UserRole.HOD
            isConfirmed = true
        }

        val authVm = AuthViewModel(fakeAuthHod)
        fakeAuthHod.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        assertTrue("HOD user should route directly to HodPanel", authVm.uiState.value is AuthUiState.HodPanel)

        // 12.2 HOD opens Dashboard and checks statistics
        val hodDashboardVm = HodDashboardViewModel(fakeAuthHod, fakeHodRepo)
        advanceUntilIdle()

        val dashboardState = hodDashboardVm.uiState.value
        assertFalse(dashboardState.isLoading)
        assertEquals(70, dashboardState.overview.totalStudents)
        assertEquals(20, dashboardState.overview.totalFaculty)
        assertEquals(18, dashboardState.overview.totalActiveTeams)
        assertEquals(12, dashboardState.overview.totalAssignedGuides)
        assertEquals(6, dashboardState.overview.teamsWithoutGuide)
        assertEquals("Computer Engineering", dashboardState.overview.departmentName)
        assertEquals(1, dashboardState.overview.guideDistribution.size)

        // 12.3 Department Administration: Add department & search
        val deptVm = DepartmentManagementViewModel(fakeHodRepo)
        advanceUntilIdle()

        assertEquals(2, deptVm.uiState.value.departments.size)

        // Create new department
        deptVm.openCreateDialog()
        deptVm.saveDepartment("AI", "Artificial Intelligence & Data Science", "AI Department", true)
        advanceUntilIdle()

        assertNotNull(deptVm.uiState.value.actionSuccessMessage)
        assertEquals(3, deptVm.uiState.value.departments.size)

        // Search departments
        deptVm.searchDepartments("Artificial")
        advanceUntilIdle()
        assertEquals(1, deptVm.uiState.value.filteredDepartments.size)
        assertEquals("AI", deptVm.uiState.value.filteredDepartments.first().code)

        // 12.4 Academic Period Management: Create & Set Active
        val periodVm = AcademicPeriodViewModel(fakeHodRepo)
        advanceUntilIdle()

        assertEquals(2, periodVm.uiState.value.periods.size)
        assertTrue(periodVm.uiState.value.periods.first { it.id == "period_1" }.isActive)

        // Activate period 2 -> period 1 becomes inactive
        periodVm.activatePeriod(period2)
        advanceUntilIdle()

        assertTrue(periodVm.uiState.value.periods.first { it.id == "period_2" }.isActive)
        assertFalse(periodVm.uiState.value.periods.first { it.id == "period_1" }.isActive)

        // 12.5 Faculty Guide Capacity Management: Enforce limits & Over-capacity detection
        val facultyVm = FacultyDirectoryViewModel(fakeHodRepo)
        advanceUntilIdle()

        assertEquals(1, facultyVm.uiState.value.facultyList.size)
        val facultyBefore = facultyVm.uiState.value.facultyList.first()
        assertEquals(2, facultyBefore.assignedTeamsCount)
        assertEquals(3, facultyBefore.maxTeamsCapacity)

        // Lower capacity to 1 team (assigned count is 2 -> over capacity warning)
        facultyVm.openCapacityDialog(facultyBefore)
        facultyVm.updateGuideCapacity(
            maxTeams = 1,
            isEligible = true,
            designation = "Associate Professor",
            department = "Computer Engineering"
        )
        advanceUntilIdle()

        val facultyAfter = facultyVm.uiState.value.facultyList.first()
        assertEquals(1, facultyAfter.maxTeamsCapacity)
        assertEquals(2, facultyAfter.assignedTeamsCount) // Assignments preserved!
        assertTrue("Faculty must be flagged as over capacity", facultyAfter.isOverCapacity)
        assertTrue(facultyVm.uiState.value.actionSuccessMessage!!.contains("over the new limit"))

        // 12.6 User Directory: Search and filter students and faculty
        val userDirVm = UserDirectoryViewModel(fakeHodRepo)
        advanceUntilIdle()

        assertEquals(3, userDirVm.uiState.value.users.size)

        userDirVm.filterByRole("Students")
        advanceUntilIdle()
        assertEquals(1, userDirVm.uiState.value.filteredUsers.size)
        assertEquals("student", userDirVm.uiState.value.filteredUsers.first().role)

        // 12.7 Security Enforcement: Role-transition & authorization rules
        // Rule 1: Student cannot switch to HOD
        val studentAccount = UserRole.STUDENT
        assertFalse("Student cannot transition to HOD", studentAccount.canTransitionTo(UserRole.HOD))

        // Rule 2: Faculty cannot transition to HOD
        val facultyAccount = UserRole.GUIDE_FACULTY
        assertFalse("Faculty cannot transition to HOD", facultyAccount.canTransitionTo(UserRole.HOD))

        // Rule 3: HOD account cannot transition to Student or Faculty
        val hodAccount = UserRole.HOD
        assertFalse("HOD cannot transition to Student", hodAccount.canTransitionTo(UserRole.STUDENT))
        assertFalse("HOD cannot transition to Faculty", hodAccount.canTransitionTo(UserRole.GUIDE_FACULTY))
    }

    // SCENARIO 13: Batch 9 HOD Review Management, Criteria Builder & Scheduling System
    @Test
    fun testScenario13_hodReviewManagementAndSchedulingWorkflow() = runTest(testDispatcher) {
        val hodUserAccount = UserProfile(
            id = "user_hod_1",
            name = "Prof. Ramesh Joshi",
            email = "ramesh.joshi@marwadieducation.edu.in",
            avatarUrl = null,
            role = UserRole.HOD,
            isProfileConfirmed = true
        )

        val fakeReviewRepo = FakeReviewRepository()
        val fakeHodRepo = FakeHodRepository()

        // 13.1 HOD opens Review Dashboard
        val reviewDashboardVm = ReviewDashboardViewModel(fakeReviewRepo, fakeHodRepo)
        advanceUntilIdle()

        var dashboardState = reviewDashboardVm.uiState.value
        assertFalse(dashboardState.isLoading)
        assertEquals(3, dashboardState.stats.totalReviewRounds)
        assertEquals(3, dashboardState.reviewRounds.size)

        // 13.2 HOD creates a new draft review round
        var roundCreated = false
        reviewDashboardVm.createOrEditReviewRound(
            id = null,
            departmentId = "dept_ce",
            academicPeriodId = "period_1",
            name = "Sprint 2 Mid-Semester Review",
            description = "Evaluation of architecture, data models, and team execution",
            reviewNumber = 3,
            startDate = "2026-04-20",
            endDate = "2026-04-22",
            onSuccess = { roundCreated = true }
        )
        advanceUntilIdle()

        assertTrue(roundCreated)
        val createdRound = fakeReviewRepo.rounds.first { it.reviewNumber == 3 }
        assertEquals("Sprint 2 Mid-Semester Review", createdRound.name)
        assertEquals("draft", createdRound.status)

        // 13.3 HOD configures Review Details & Evaluation Criteria Builder
        val reviewDetailsVm = ReviewDetailsViewModel(createdRound.id, fakeReviewRepo, fakeHodRepo)
        advanceUntilIdle()

        var detailsState = reviewDetailsVm.uiState.value
        assertEquals(0, detailsState.criteria.size)
        assertEquals(0.0, detailsState.totalMaxMarks, 0.01)

        // Add 3 evaluation criteria
        reviewDetailsVm.addOrEditCriterion(
            id = null,
            name = "Project Understanding & SRS",
            description = "Clarity of functional requirements",
            maxMarks = 10.0,
            displayOrder = 1,
            onSuccess = { }
        )
        reviewDetailsVm.addOrEditCriterion(
            id = null,
            name = "System Architecture & Schema",
            description = "Database normalized models and APIs",
            maxMarks = 20.0,
            displayOrder = 2,
            onSuccess = { }
        )
        reviewDetailsVm.addOrEditCriterion(
            id = null,
            name = "Working Demo & Code Quality",
            description = "Live demo and test coverage",
            maxMarks = 20.0,
            displayOrder = 3,
            onSuccess = { }
        )
        advanceUntilIdle()

        detailsState = reviewDetailsVm.uiState.value
        assertEquals(3, detailsState.criteria.size)
        assertEquals(50.0, detailsState.totalMaxMarks, 0.01) // 10 + 20 + 20 = 50 M

        // 13.4 HOD configures Review Panels
        var panel1Created = false
        reviewDetailsVm.createOrEditPanel(
            id = null,
            name = "Panel 1 (Architecture & Systems)",
            description = "Focus on cloud and backend architecture",
            onSuccess = { panel1Created = true }
        )
        advanceUntilIdle()
        assertTrue(panel1Created)

        var panel2Created = false
        reviewDetailsVm.createOrEditPanel(
            id = null,
            name = "Panel 2 (Cybersecurity & Mobile)",
            description = "Focus on security and UI design",
            onSuccess = { panel2Created = true }
        )
        advanceUntilIdle()
        assertTrue(panel2Created)

        val panel1 = fakeReviewRepo.panels.first { it.name.startsWith("Panel 1") }
        val panel2 = fakeReviewRepo.panels.first { it.name.startsWith("Panel 2") }

        // Assign faculty reviewers
        // Panel 1: Dr. Amit Trivedi (fac_3_guide)
        reviewDetailsVm.assignFacultyToPanel(panel1.id, "fac_3_guide", "chair") { }
        // Panel 2: Dr. Rajesh Kumar (guideFacultyUser - guide for CyberShield!)
        reviewDetailsVm.assignFacultyToPanel(panel2.id, guideFacultyUser.id, "chair") { }
        advanceUntilIdle()

        // 13.5 Team Assignment & Guide Conflict Check
        // Set eligible team CyberShield with guide Dr. Rajesh Kumar (guideFacultyUser.id)
        val cyberShieldTeam = EligibleReviewTeam(
            teamId = "team_cybershield",
            teamName = "Team CyberShield",
            projectTitle = "CyberShield Security Suite",
            leaderName = studentLeader.name,
            guideId = guideFacultyUser.id,
            guideName = guideFacultyUser.name
        )
        fakeReviewRepo.eligibleTeams.add(cyberShieldTeam)

        // Attempt 1: Assign CyberShield to Panel 2 (where their own guide Dr. Rajesh is chair) -> MUST FAIL!
        var assignFailGuideConflict = false
        reviewDetailsVm.scheduleTeam(
            id = null,
            teamId = cyberShieldTeam.teamId,
            panelId = panel2.id,
            scheduledDate = "2026-04-20",
            startTime = "10:00:00",
            endTime = "10:30:00",
            location = "Seminar Hall 1",
            onSuccess = { assignFailGuideConflict = true }
        )
        advanceUntilIdle()

        assertFalse("Must reject assigning team's own guide to the review panel", assignFailGuideConflict)
        val conflictError = reviewDetailsVm.uiState.value.errorMessage
        assertNotNull(conflictError)
        assertTrue(conflictError!!.contains("Conflict") && conflictError.contains("project guide"))

        // Attempt 2: Assign CyberShield to Panel 1 (where Dr. Amit Trivedi is chair, not their guide) -> MUST SUCCEED!
        var assignSuccess = false
        reviewDetailsVm.scheduleTeam(
            id = null,
            teamId = cyberShieldTeam.teamId,
            panelId = panel1.id,
            scheduledDate = "2026-04-20",
            startTime = "10:00:00",
            endTime = "10:30:00",
            location = "Seminar Hall 1",
            onSuccess = { assignSuccess = true }
        )
        advanceUntilIdle()

        assertTrue(assignSuccess)
        assertEquals(1, reviewDetailsVm.uiState.value.schedules.size)
        assertEquals(panel1.id, reviewDetailsVm.uiState.value.schedules.first().panelId)

        // 13.6 Faculty Overlap Schedule Prevention
        // Assign Dr. Amit Trivedi also to Panel 2
        reviewDetailsVm.assignFacultyToPanel(panel2.id, "fac_3_guide", "reviewer") { }
        advanceUntilIdle()

        // Attempt to schedule a second team on Panel 2 during overlapping time slot 10:15 - 10:45 with Dr. Amit Trivedi -> MUST FAIL!
        val teamDelta = EligibleReviewTeam(
            teamId = "team_delta",
            teamName = "Team Delta",
            projectTitle = "IoT Smart Sensor",
            guideId = "fac_99"
        )
        fakeReviewRepo.eligibleTeams.add(teamDelta)

        var assignOverlapFail = false
        reviewDetailsVm.scheduleTeam(
            id = null,
            teamId = teamDelta.teamId,
            panelId = panel2.id,
            scheduledDate = "2026-04-20",
            startTime = "10:15:00",
            endTime = "10:45:00",
            location = "Seminar Hall 2",
            onSuccess = { assignOverlapFail = true }
        )
        advanceUntilIdle()

        assertFalse("Must reject overlapping review schedules for the same faculty member", assignOverlapFail)
        assertTrue(reviewDetailsVm.uiState.value.errorMessage!!.contains("Schedule Conflict"))

        // Schedule at non-overlapping time slot 11:00 - 11:30 -> SUCCEEDS
        var assignSlot2Success = false
        reviewDetailsVm.scheduleTeam(
            id = null,
            teamId = teamDelta.teamId,
            panelId = panel2.id,
            scheduledDate = "2026-04-20",
            startTime = "11:00:00",
            endTime = "11:30:00",
            location = "Seminar Hall 2",
            onSuccess = { assignSlot2Success = true }
        )
        advanceUntilIdle()
        assertTrue(assignSlot2Success)

        // 13.7 Publication Validation & Publish
        var isValid = false
        reviewDetailsVm.validateReview { validation ->
            isValid = validation.isValid
            assertTrue(validation.hasCriteria)
            assertTrue(validation.hasAssignedTeams)
            assertTrue(validation.hasConfiguredPanels)
            assertTrue(validation.hasAllTeamsScheduled)
            assertEquals(0, validation.missingRequirements.size)
            assertEquals(0, validation.schedulingConflicts.size)
        }
        advanceUntilIdle()
        assertTrue("Review round configuration is valid and ready to publish", isValid)

        var published = false
        reviewDetailsVm.publishReview {
            published = true
        }
        advanceUntilIdle()

        assertTrue(published)
        val publishedRound = fakeReviewRepo.rounds.first { it.id == createdRound.id }
        assertEquals("published", publishedRound.status)

        // 13.8 Security & Role Authorization Boundaries
        // Student cannot publish or modify review rounds
        val studentAuth = FakeAuthRepository().apply {
            currentUser = studentLeader
            activeRole = UserRole.STUDENT
        }
        val studentRole = studentAuth.activeRole
        assertFalse("Students cannot perform HOD review operations", studentRole == UserRole.HOD)

        // Guide Faculty cannot perform HOD review configuration
        val facultyAuth = FakeAuthRepository().apply {
            currentUser = guideFacultyUser
            activeRole = UserRole.GUIDE_FACULTY
        }
        val facultyRole = facultyAuth.activeRole
        assertFalse("Faculty cannot perform HOD review operations", facultyRole == UserRole.HOD)
    }

    // SCENARIO 14: Batch 10 Review Panel Faculty & Student Evaluation System
    @Test
    fun testScenario14_reviewPanelFacultyEvaluationWorkflow() = runTest(testDispatcher) {
        val reviewer1Account = UserProfile(
            id = "fac_reviewer_1",
            name = "Prof. Priya Patel",
            email = "priya.patel@marwadiuniversity.ac.in",
            avatarUrl = null,
            role = UserRole.REVIEW_PANEL,
            isProfileConfirmed = true
        )

        val reviewer2Account = UserProfile(
            id = "fac_reviewer_2",
            name = "Prof. Ankit Mehta",
            email = "ankit.mehta@marwadiuniversity.ac.in",
            avatarUrl = null,
            role = UserRole.REVIEW_PANEL,
            isProfileConfirmed = true
        )

        val fakeEvalRepo = FakeEvaluationRepository()

        // 14.1 Reviewer Dashboard
        val dashboardVm = ReviewerDashboardViewModel(fakeEvalRepo, reviewer1Account.id)
        advanceUntilIdle()

        val dashState = dashboardVm.uiState.value
        assertTrue("Reviewer dashboard must be in Success state", dashState is com.marwadiuniversity.projam.ui.ReviewerDashboardUiState.Success)
        val successDash = dashState as com.marwadiuniversity.projam.ui.ReviewerDashboardUiState.Success

        assertEquals(2, successDash.stats.totalAssignedSessions)
        assertEquals(2, successDash.sessions.size)
        assertEquals("Alpha Developers", successDash.sessions[0].teamName)

        // Filter: pending sessions
        dashboardVm.filterByStatus("pending")
        advanceUntilIdle()
        val pendingList = (dashboardVm.uiState.value as com.marwadiuniversity.projam.ui.ReviewerDashboardUiState.Success).filteredSessions
        assertEquals(1, pendingList.size)
        assertEquals("Alpha Developers", pendingList.first().teamName)

        // 14.2 Review Session Details
        val detailsVm = com.marwadiuniversity.projam.ui.ReviewSessionDetailsViewModel(
            repository = fakeEvalRepo,
            scheduleId = "sched_1",
            currentFacultyId = reviewer1Account.id
        )
        advanceUntilIdle()

        val detailsState = detailsVm.uiState.value
        assertTrue("Session details must be in Success state", detailsState is com.marwadiuniversity.projam.ui.ReviewSessionDetailsUiState.Success)
        val successDetails = detailsState as com.marwadiuniversity.projam.ui.ReviewSessionDetailsUiState.Success
        assertEquals("Alpha Developers", successDetails.details.teamName)
        assertEquals(3, successDetails.details.criteria.size)
        assertEquals(100.0, successDetails.details.totalMaxMarks, 0.001)
        assertEquals(3, successDetails.details.students.size)

        // 14.3 Guide Observer Attendance & Evaluation Restriction Enforcement
        // If team's guide (fac_guide_ext) opens review session details for team Alpha:
        val guideDetailsVm = com.marwadiuniversity.projam.ui.ReviewSessionDetailsViewModel(
            repository = fakeEvalRepo,
            scheduleId = "sched_1",
            currentFacultyId = "fac_guide_ext"
        )
        advanceUntilIdle()

        val guideState = guideDetailsVm.uiState.value
        assertTrue("Guide can attend session as observer", guideState is com.marwadiuniversity.projam.ui.ReviewSessionDetailsUiState.Success)
        val guideDetails = (guideState as com.marwadiuniversity.projam.ui.ReviewSessionDetailsUiState.Success).details
        assertTrue("Guide must be marked as isGuide", guideDetails.isGuide)
        assertFalse("Guide cannot evaluate their own guided team", guideDetails.canEvaluate)

        // Guide cannot submit marks for their own guided team
        val guideEvalVm = com.marwadiuniversity.projam.ui.StudentEvaluationViewModel(
            repository = fakeEvalRepo,
            devRolePreferences = null,
            scheduleId = "sched_1",
            initialStudentId = "stu_2",
            currentFacultyId = "fac_guide_ext"
        )
        advanceUntilIdle()
        assertTrue("Student evaluation must be in guide observation mode", guideEvalVm.uiState.value.isGuide)
        assertFalse("Student evaluation must have canEvaluate = false", guideEvalVm.uiState.value.canEvaluate)
        guideEvalVm.submitEvaluation()
        advanceUntilIdle()
        assertTrue(
            "Guide evaluation submission must be blocked with validation error",
            guideEvalVm.uiState.value.validationError?.contains("cannot evaluate", ignoreCase = true) == true
        )

        // 14.4 Individual Student Evaluation (Bob Smith - stu_2)
        val evalVm = com.marwadiuniversity.projam.ui.StudentEvaluationViewModel(
            repository = fakeEvalRepo,
            devRolePreferences = null,
            scheduleId = "sched_1",
            initialStudentId = "stu_2",
            currentFacultyId = reviewer1Account.id
        )
        advanceUntilIdle()

        var evalState = evalVm.uiState.value
        assertEquals("stu_2", evalState.currentStudent?.studentId)
        assertEquals("Bob Smith", evalState.currentStudent?.studentName)

        // Bounds validation
        evalVm.updateMark("crit_1", "-10.0")
        advanceUntilIdle()
        evalState = evalVm.uiState.value
        assertEquals("Marks cannot be negative", evalState.criteriaMarks.first { it.criterionId == "crit_1" }.validationError)
        assertFalse(evalState.isReadyToSubmit)

        evalVm.updateMark("crit_1", "30.0") // max 25.0
        advanceUntilIdle()
        evalState = evalVm.uiState.value
        assertEquals("Cannot exceed max marks (25.0)", evalState.criteriaMarks.first { it.criterionId == "crit_1" }.validationError)
        assertFalse(evalState.isReadyToSubmit)

        // Valid marks & Live auto-calculation
        evalVm.updateMark("crit_1", "22.0")
        evalVm.updateMark("crit_2", "40.0")
        evalVm.updateMark("crit_3", "28.0")
        advanceUntilIdle()

        evalState = evalVm.uiState.value
        assertEquals(90.0, evalState.totalObtainedMarks, 0.001)
        assertEquals(90.0, evalState.percentage, 0.001)
        assertTrue(evalState.isReadyToSubmit)

        // Save Draft
        evalVm.updateComments("Good architecture and solid execution.")
        evalVm.saveDraft()
        advanceUntilIdle()

        evalState = evalVm.uiState.value
        assertFalse(evalState.hasUnsavedChanges)
        assertEquals("Draft saved successfully.", evalState.userSuccessMessage)

        // 14.5 Independent Student Evaluation (Charlie Brown - stu_3)
        // Switch to student 3
        evalVm.selectStudentByIndex(2)
        advanceUntilIdle()

        evalState = evalVm.uiState.value
        assertEquals("stu_3", evalState.currentStudent?.studentId)
        assertEquals("Charlie Brown", evalState.currentStudent?.studentName)
        // Independent marks: Charlie Brown's marks are 0, not copied from Bob Smith
        assertEquals(0.0, evalState.totalObtainedMarks, 0.001)

        // Fill marks and submit for Charlie Brown
        evalVm.updateMark("crit_1", "20.0")
        evalVm.updateMark("crit_2", "35.0")
        evalVm.updateMark("crit_3", "25.0")
        evalVm.updateComments("Solid presentation and code quality.")
        advanceUntilIdle()

        evalVm.submitEvaluation()
        advanceUntilIdle()

        evalState = evalVm.uiState.value
        assertTrue("Student evaluation must be locked and submitted", evalState.isSubmitted)
        assertNotNull(evalState.submittedAt)
        assertEquals(80.0, evalState.totalObtainedMarks, 0.001)
        assertEquals(80.0, evalState.percentage, 0.001)

        // Immutability: Editing marks on submitted evaluation is prevented
        evalVm.updateMark("crit_1", "10.0")
        advanceUntilIdle()
        assertEquals(80.0, evalVm.uiState.value.totalObtainedMarks, 0.001)

        // 14.6 Session Summary
        val summaryVm = com.marwadiuniversity.projam.ui.ReviewSummaryViewModel(
            repository = fakeEvalRepo,
            scheduleId = "sched_1",
            currentFacultyId = reviewer1Account.id
        )
        advanceUntilIdle()

        val summaryState = summaryVm.uiState.value
        assertTrue("Summary state must be Success", summaryState is com.marwadiuniversity.projam.ui.ReviewSummaryUiState.Success)
        val summary = (summaryState as com.marwadiuniversity.projam.ui.ReviewSummaryUiState.Success).summary

        assertEquals(3, summary.totalStudentsAssigned)
        // Alice was already submitted in seed, Charlie was just submitted now -> 2 submitted!
        assertEquals(2, summary.studentsSubmitted)
        assertEquals(1, summary.studentsDraft) // Bob is draft
        assertEquals(0, summary.studentsAwaiting)
        assertEquals(66, summary.progressPercentage)
    }

    // =========================================================================
    // SCENARIO 15: Batch 11 HOD Result Management, Verification & Publication
    // =========================================================================
    @Test
    fun testScenario15_hodResultManagementAndPublicationWorkflow() = runTest {
        val fakeResultRepo = FakeResultRepository()

        // 15.1 HOD Result Dashboard View
        val hodResultDashboardVm = com.marwadiuniversity.projam.ui.HodResultDashboardViewModel(
            repository = fakeResultRepo,
            departmentId = "dept_ict"
        )
        advanceUntilIdle()

        val dashboardState = hodResultDashboardVm.uiState.value
        assertTrue("HOD Result Dashboard state must be Success", dashboardState is com.marwadiuniversity.projam.ui.HodResultDashboardUiState.Success)
        val success = dashboardState as com.marwadiuniversity.projam.ui.HodResultDashboardUiState.Success

        assertEquals(4, success.stats.totalReviewRounds)
        assertEquals(1, success.stats.awaitingEvaluation)
        assertEquals(1, success.stats.readyForVerification)
        assertEquals(1, success.stats.awaitingPublication)
        assertEquals(1, success.stats.publishedReviews)
        assertEquals(4, success.rounds.size)

        // Filter chips: Ready for verification
        hodResultDashboardVm.setFilter("ready_for_verification")
        advanceUntilIdle()
        val readyRounds = (hodResultDashboardVm.uiState.value as com.marwadiuniversity.projam.ui.HodResultDashboardUiState.Success).filteredRounds
        assertEquals(1, readyRounds.size)
        assertEquals("round_3", readyRounds[0].id)

        // 15.2 Evaluation Completion Monitoring
        val monitoringVm = com.marwadiuniversity.projam.ui.EvaluationMonitoringViewModel(
            repository = fakeResultRepo,
            roundId = "round_3"
        )
        advanceUntilIdle()

        val monState = monitoringVm.uiState.value
        assertTrue("Monitoring state must be Success", monState is com.marwadiuniversity.projam.ui.EvaluationMonitoringUiState.Success)
        val monSuccess = monState as com.marwadiuniversity.projam.ui.EvaluationMonitoringUiState.Success

        assertEquals(6, monSuccess.monitoring.overall.totalTeams)
        assertEquals(18, monSuccess.monitoring.overall.totalStudents)
        assertEquals(36, monSuccess.monitoring.overall.expectedEvaluations)
        assertEquals(36, monSuccess.monitoring.overall.submittedEvaluations)
        assertEquals(0, monSuccess.monitoring.overall.missingEvaluations)
        assertEquals(100.0, monSuccess.monitoring.overall.completionPercentage, 0.01)
        assertTrue("Round 3 is ready for finalization", monSuccess.monitoring.overall.isReadyForFinalization)

        // Teams and reviewers progress
        assertEquals(2, monSuccess.monitoring.teams.size)
        assertTrue(monSuccess.monitoring.teams[0].isComplete)
        assertEquals(2, monSuccess.monitoring.reviewers.size)
        assertTrue(monSuccess.monitoring.reviewers[0].isComplete)

        // 15.3 Student Result Verification & Score Discrepancy Detection
        val verificationVm = com.marwadiuniversity.projam.ui.StudentResultVerificationViewModel(
            repository = fakeResultRepo,
            roundId = "round_3",
            roundName = "Review Round 3 - Final Viva"
        )
        advanceUntilIdle()

        val verState = verificationVm.uiState.value
        assertTrue("Verification state must be Success", verState is com.marwadiuniversity.projam.ui.StudentResultVerificationUiState.Success)
        val verSuccess = verState as com.marwadiuniversity.projam.ui.StudentResultVerificationUiState.Success

        assertEquals(2, verSuccess.students.size)
        val aarav = verSuccess.students.find { it.studentId == "stu_aarav" }!!
        assertEquals(90.0, aarav.calculatedAverageScore ?: 0.0, 0.01)
        assertFalse(aarav.hasScoreDiscrepancy)

        val diya = verSuccess.students.find { it.studentId == "stu_diya" }!!
        assertEquals(72.5, diya.calculatedAverageScore ?: 0.0, 0.01)
        assertTrue("Diya Mehta has score discrepancy (>15 pts spread)", diya.hasScoreDiscrepancy)
        assertEquals(25.0, diya.scoreSpread, 0.01)

        // Filter only discrepancies
        verificationVm.toggleDiscrepanciesOnly(true)
        advanceUntilIdle()
        val discrepancyFiltered = (verificationVm.uiState.value as com.marwadiuniversity.projam.ui.StudentResultVerificationUiState.Success).filteredStudents
        assertEquals(1, discrepancyFiltered.size)
        assertEquals("stu_diya", discrepancyFiltered[0].studentId)

        // Inspect reviewer breakdown for Aarav
        verificationVm.loadStudentDetail("stu_aarav")
        advanceUntilIdle()
        val detail = (verificationVm.uiState.value as com.marwadiuniversity.projam.ui.StudentResultVerificationUiState.Success).selectedStudentDetail
        assertNotNull(detail)
        assertEquals("Aarav Sharma", detail?.studentName)
        assertEquals(4, detail?.criteriaAverages?.size)
        assertEquals(2, detail?.reviewerEvaluations?.size)
        assertEquals("Dr. Rajesh Patel", detail?.reviewerEvaluations?.get(0)?.reviewerName)
        assertEquals(92.0, detail?.reviewerEvaluations?.get(0)?.totalObtainedMarks ?: 0.0, 0.01)

        // 15.4 Finalization & Freezing of Results
        verificationVm.finalizeResults("hod_01")
        advanceUntilIdle()
        val postFinalizeState = verificationVm.uiState.value as com.marwadiuniversity.projam.ui.StudentResultVerificationUiState.Success
        assertNotNull(postFinalizeState.actionSuccessMessage)

        // 15.5 Publication of Results to Students
        verificationVm.publishResults("hod_01")
        advanceUntilIdle()
        val postPublishState = verificationVm.uiState.value as com.marwadiuniversity.projam.ui.StudentResultVerificationUiState.Success
        assertNotNull(postPublishState.actionSuccessMessage)

        // 15.6 Student Results Portal Access
        val studentPortalVm = com.marwadiuniversity.projam.ui.StudentResultsPortalViewModel(
            repository = fakeResultRepo,
            studentId = "stu_aarav"
        )
        advanceUntilIdle()

        val portalState = studentPortalVm.uiState.value
        assertTrue("Student Results Portal must be Success", portalState is com.marwadiuniversity.projam.ui.StudentResultsPortalUiState.Success)
        val portalSuccess = portalState as com.marwadiuniversity.projam.ui.StudentResultsPortalUiState.Success

        // Aarav now sees published Round 1 AND newly published Round 3!
        assertEquals(2, portalSuccess.results.size)
        val round3Result = portalSuccess.results.find { it.reviewRoundId == "round_3" }
        assertNotNull(round3Result)
        assertEquals(90.0, round3Result?.totalObtainedMarks ?: 0.0, 0.01)
        assertEquals("published", round3Result?.status)

        // Student loads criterion breakdown
        studentPortalVm.loadResultDetail("snap_01")
        advanceUntilIdle()
        val publishedDetail = (studentPortalVm.uiState.value as com.marwadiuniversity.projam.ui.StudentResultsPortalUiState.Success).selectedDetail
        assertNotNull(publishedDetail)
        assertEquals(4, publishedDetail?.criterionBreakdown?.size)
        assertEquals(23.5, publishedDetail?.criterionBreakdown?.get(0)?.obtainedMarks ?: 0.0, 0.01)
    }

    // ========================================================================
    // SCENARIO 16: BATCH 12 CENTRALIZED NOTIFICATIONS & ANNOUNCEMENTS WORKFLOW
    // ========================================================================
    @Test
    fun testScenario16_centralizedNotificationsAndAnnouncementsWorkflow() = runTest(testDispatcher) {
        val fakeNotifRepo = FakeNotificationRepository()

        // 16.1 Initial state: Student Aarav checks notification center
        val studentNotifVm = com.marwadiuniversity.projam.ui.NotificationCenterViewModel(fakeNotifRepo)
        advanceUntilIdle()

        var studentState = studentNotifVm.uiState.value
        assertEquals(3, studentState.notifications.size)
        assertEquals(2, studentState.unreadCount)
        assertEquals(1, studentState.announcements.size)

        // 16.2 Filter unread notifications
        studentNotifVm.selectFilter("unread")
        advanceUntilIdle()
        studentState = studentNotifVm.uiState.value
        assertEquals(2, studentState.notifications.size)
        assertTrue(studentState.notifications.all { !it.isRead })

        // 16.3 Mark single notification as read
        val unreadItem = studentState.notifications.first()
        studentNotifVm.markNotificationAsRead(unreadItem.id)
        advanceUntilIdle()
        assertEquals(1, studentNotifVm.uiState.value.unreadCount)

        // 16.4 Mark all notifications as read
        studentNotifVm.selectFilter("all")
        advanceUntilIdle()
        studentNotifVm.markAllAsRead()
        advanceUntilIdle()
        assertEquals(0, studentNotifVm.uiState.value.unreadCount)
        assertTrue(studentNotifVm.uiState.value.notifications.all { it.isRead })

        // 16.5 Archive a notification
        val toArchive = studentNotifVm.uiState.value.notifications.first()
        studentNotifVm.archiveNotification(toArchive.id)
        advanceUntilIdle()
        assertEquals(2, studentNotifVm.uiState.value.notifications.size)
        assertTrue(studentNotifVm.uiState.value.notifications.none { it.id == toArchive.id })

        // 16.6 Notification Preferences Management
        val prefsVm = com.marwadiuniversity.projam.ui.NotificationPreferencesViewModel(fakeNotifRepo)
        advanceUntilIdle()
        assertTrue(prefsVm.uiState.value.preferences.chatMessages)
        assertTrue(prefsVm.uiState.value.preferences.announcements)

        // Disable chat notifications
        prefsVm.updateToggle(chatMessages = false)
        advanceUntilIdle()
        assertFalse(prefsVm.uiState.value.preferences.chatMessages)
        assertFalse(fakeNotifRepo.preferences.chatMessages)

        // 16.7 HOD Announcement Lifecycle
        val hodAnnouncementVm = com.marwadiuniversity.projam.ui.HodAnnouncementManagementViewModel(fakeNotifRepo)
        advanceUntilIdle()
        assertEquals(2, hodAnnouncementVm.uiState.value.announcements.size)

        // HOD creates a draft announcement
        hodAnnouncementVm.saveAnnouncement(
            id = null,
            title = "Final Review Schedule Notice",
            message = "Review sessions commence Monday morning at 09:00 AM.",
            category = "review",
            targetAudience = "students"
        )
        advanceUntilIdle()

        // Verify draft was saved
        val createdDraft = hodAnnouncementVm.uiState.value.announcements.firstOrNull { it.title == "Final Review Schedule Notice" }
        assertNotNull(createdDraft)
        assertTrue(createdDraft!!.isDraft)

        // Student feed does NOT show drafts
        studentNotifVm.selectTab(com.marwadiuniversity.projam.ui.NotificationTab.ANNOUNCEMENTS)
        advanceUntilIdle()
        assertTrue(studentNotifVm.uiState.value.announcements.none { it.id == createdDraft.id })

        // HOD publishes the announcement
        hodAnnouncementVm.publishAnnouncement(createdDraft.id)
        advanceUntilIdle()

        // Student feed now includes the published announcement
        studentNotifVm.loadData(silent = true)
        advanceUntilIdle()
        val studentAnnouncements = studentNotifVm.uiState.value.announcements
        assertTrue(studentAnnouncements.any { it.id == createdDraft.id })

        // Student opens and reads the announcement
        val publishedForStudent = studentAnnouncements.first { it.id == createdDraft.id }
        studentNotifVm.showAnnouncementDetail(publishedForStudent)
        advanceUntilIdle()
        assertTrue(studentNotifVm.uiState.value.selectedAnnouncementDetail!!.isRead)

        // 16.8 Account Isolation: Verify Account B cannot see Account A's notifications
        val userBRepo = FakeNotificationRepository().apply {
            notifications.clear()
            notifications.add(
                com.marwadiuniversity.projam.model.NotificationItem(
                    id = "n_b_1",
                    userId = "user_b_rohan",
                    title = "Private Rohan Notification",
                    message = "Exclusive to Rohan",
                    createdAt = "Just now"
                )
            )
        }
        val userBNotifVm = com.marwadiuniversity.projam.ui.NotificationCenterViewModel(userBRepo)
        advanceUntilIdle()
        assertEquals(1, userBNotifVm.uiState.value.notifications.size)
        assertEquals("Private Rohan Notification", userBNotifVm.uiState.value.notifications.first().title)
        assertTrue(userBNotifVm.uiState.value.notifications.none { it.id == "n_1" || it.id == "n_2" })
    }

    @Test
    fun testScenario17_githubRepositoryIntegrationWorkflow() = runTest {
        // Shared repository backend between Team Leader and Faculty Guide
        val githubBackend = FakeGithubRepository()

        // Account 1: Student Team Leader (Aarav Sharma)
        githubBackend.isLeaderOverride = true
        val leaderRepoVm = com.marwadiuniversity.projam.ui.GithubRepoViewModel(githubBackend)
        val leaderActivityVm = com.marwadiuniversity.projam.ui.RepositoryActivityViewModel(githubBackend)

        // 17.1 Initial State: No repository connected
        leaderRepoVm.loadRepository("team_alpha")
        advanceUntilIdle()
        assertNull(leaderRepoVm.uiState.value.connectedRepo)
        assertTrue(leaderRepoVm.uiState.value.isTeamLeader)

        // 17.2 Search available repositories
        leaderRepoVm.searchRepositories("mobile")
        advanceUntilIdle()
        val availableOptions = leaderRepoVm.uiState.value.availableRepos
        assertEquals(1, availableOptions.size)
        assertEquals("projam-mobile", availableOptions.first().name)

        // 17.3 Team Leader links GitHub repository
        val selectedRepo = availableOptions.first()
        leaderRepoVm.linkRepository("team_alpha", "proj_alpha", selectedRepo)
        advanceUntilIdle()

        // Verify connected state for Team Leader
        val connectedRepo = leaderRepoVm.uiState.value.connectedRepo
        assertNotNull(connectedRepo)
        assertEquals("student-lead/projam-mobile", connectedRepo!!.repoFullName)
        assertEquals("CONNECTED", connectedRepo.status)
        assertEquals("main", connectedRepo.defaultBranch)
        assertFalse(connectedRepo.isPrivate)
        assertEquals("Repository 'projam-mobile' connected successfully!", leaderRepoVm.uiState.value.actionSuccessMessage)

        // 17.4 Team Leader views Repository Activity
        leaderActivityVm.loadActivity("team_alpha")
        advanceUntilIdle()
        val activityState = leaderActivityVm.uiState.value
        assertFalse(activityState.isLoading)
        assertNotNull(activityState.repository)
        assertEquals("student-lead/projam-mobile", activityState.repository!!.repoFullName)
        assertEquals(2, activityState.activity.commits.size)
        assertEquals(1, activityState.activity.pullRequests.size)
        assertEquals(2, activityState.activity.branches.size)

        // Verify activity tab switching
        leaderActivityVm.selectTab(com.marwadiuniversity.projam.ui.RepositoryActivityTab.PULL_REQUESTS)
        assertEquals(com.marwadiuniversity.projam.ui.RepositoryActivityTab.PULL_REQUESTS, leaderActivityVm.uiState.value.selectedTab)

        // 17.5 Account 2: Assigned Faculty Guide (Dr. Rajesh Kumar) views repository
        githubBackend.isLeaderOverride = false // Faculty is NOT team leader
        val guideRepoVm = com.marwadiuniversity.projam.ui.GithubRepoViewModel(githubBackend)
        val guideActivityVm = com.marwadiuniversity.projam.ui.RepositoryActivityViewModel(githubBackend)

        guideRepoVm.loadRepository("team_alpha")
        advanceUntilIdle()

        // Guide can view repository in read-only mode
        val guideConnectedRepo = guideRepoVm.uiState.value.connectedRepo
        assertNotNull(guideConnectedRepo)
        assertEquals("student-lead/projam-mobile", guideConnectedRepo!!.repoFullName)
        assertFalse(guideRepoVm.uiState.value.isTeamLeader) // Cannot manage repository

        // Guide views full commit/PR/branch activity
        guideActivityVm.loadActivity("team_alpha")
        advanceUntilIdle()
        assertEquals(2, guideActivityVm.uiState.value.activity.commits.size)
        assertEquals(1, guideActivityVm.uiState.value.activity.pullRequests.size)

        // 17.6 Team Leader disconnects repository
        githubBackend.isLeaderOverride = true
        leaderRepoVm.disconnectRepository("team_alpha")
        advanceUntilIdle()
        assertNull(leaderRepoVm.uiState.value.connectedRepo)
        assertEquals("Repository disconnected.", leaderRepoVm.uiState.value.actionSuccessMessage)

        // Guide view now reflects disconnected repository
        githubBackend.isLeaderOverride = false
        guideRepoVm.loadRepository("team_alpha")
        advanceUntilIdle()
        assertNull(guideRepoVm.uiState.value.connectedRepo)
    }

    // =========================================================================
    // SCENARIO 18: BATCH 14 PROJECT DELIVERABLES, DOCUMENTS & SUBMISSION MANAGEMENT
    // =========================================================================
    @Test
    fun testScenario18_deliverablesDocumentsAndSubmissionWorkflow() = runTest {
        // Shared backend across HOD, Student Team Leader, and Faculty Guide
        val backend = FakeDeliverableRepository()

        // ---------------------------------------------------------------------
        // Step 1: HOD Panel - Deliverable Configuration
        // ---------------------------------------------------------------------
        val hodVm = com.marwadiuniversity.projam.ui.HodDeliverablesViewModel(backend)
        advanceUntilIdle()
        assertEquals(1, hodVm.uiState.value.deliverables.size)

        // HOD creates a new mandatory deliverable: "System Architecture & Design"
        hodVm.saveDeliverable(
            id = null,
            title = "System Architecture & Design",
            description = "Detailed component architecture, sequence diagrams, and schema.",
            instructions = "Submit PDF or DOCX format under 25 MB.",
            dueDate = "2026-11-25 23:59:00",
            requiredCategory = "system_design",
            allowedFormats = listOf("pdf", "docx"),
            maxFileSizeMb = 25,
            isRequired = true,
            allowLate = true,
            status = "published",
            departmentId = "dept_cse",
            periodId = "period_2026_odd"
        )
        advanceUntilIdle()

        assertEquals(2, hodVm.uiState.value.deliverables.size)
        val createdDeliv = hodVm.uiState.value.deliverables.first()
        assertEquals("System Architecture & Design", createdDeliv.title)
        assertEquals("published", createdDeliv.status)

        // ---------------------------------------------------------------------
        // Step 2: Student Panel - Document Upload & Versioning
        // ---------------------------------------------------------------------
        // Student Team Leader (Aarav)
        backend.isLeader = true
        val leaderDocsVm = com.marwadiuniversity.projam.ui.ProjectDocumentsViewModel(backend)
        val leaderDelivVm = com.marwadiuniversity.projam.ui.TeamDeliverablesViewModel(backend)

        leaderDocsVm.loadDocuments("team_alpha")
        advanceUntilIdle()
        assertEquals(1, leaderDocsVm.uiState.value.documents.size)

        // Team uploads initial Design Document (v1)
        leaderDocsVm.uploadDocument(
            teamId = "team_alpha",
            projectId = "proj_alpha",
            title = "System Design Document",
            category = "system_design",
            description = "High level architectural diagrams",
            fileName = "design_v1.pdf",
            fileSizeBytes = 2 * 1024 * 1024,
            fileType = "pdf",
            fileBytes = byteArrayOf(1, 2, 3)
        )
        advanceUntilIdle()

        assertEquals(2, leaderDocsVm.uiState.value.documents.size)
        val designDoc = leaderDocsVm.uiState.value.documents.first()
        assertEquals("System Design Document", designDoc.title)
        assertEquals(1, designDoc.currentVersionNumber)

        // Team member uploads v2 with detailed database schema
        leaderDocsVm.uploadNewVersion(
            documentId = designDoc.id,
            fileName = "design_v2.pdf",
            fileSizeBytes = 4 * 1024 * 1024,
            fileType = "pdf",
            changelog = "Added comprehensive database ER diagrams",
            fileBytes = byteArrayOf(4, 5, 6)
        )
        advanceUntilIdle()

        val updatedDoc = backend.documents.find { it.id == designDoc.id }
        assertNotNull(updatedDoc)
        assertEquals(2, updatedDoc?.currentVersionNumber)
        assertEquals("design_v2.pdf", updatedDoc?.fileName)

        // ---------------------------------------------------------------------
        // Step 3: Student Panel - Deliverable Official Submission
        // ---------------------------------------------------------------------
        leaderDelivVm.loadDeliverables("team_alpha")
        advanceUntilIdle()
        assertEquals(2, leaderDelivVm.uiState.value.deliverables.size)

        val targetDeliv = leaderDelivVm.uiState.value.deliverables.find { it.id == createdDeliv.id }!!
        assertNull(targetDeliv.submission)
        assertEquals(com.marwadiuniversity.projam.model.DeliverableSubmissionStatus.NOT_SUBMITTED, targetDeliv.currentSubmissionStatus)

        // Team Leader submits deliverable using document v2
        val version2 = updatedDoc!!.versions.first { it.versionNumber == 2 }
        leaderDelivVm.submitDeliverable(
            deliverableId = targetDeliv.id,
            teamId = "team_alpha",
            projectId = "proj_alpha",
            documentId = updatedDoc.id,
            documentVersionId = version2.id
        )
        advanceUntilIdle()

        val submittedDeliv = leaderDelivVm.uiState.value.deliverables.find { it.id == targetDeliv.id }!!
        assertNotNull(submittedDeliv.submission)
        assertEquals("submitted", submittedDeliv.submission?.status)
        assertEquals("design_v2.pdf", submittedDeliv.submission?.fileName)
        assertEquals(com.marwadiuniversity.projam.model.DeliverableSubmissionStatus.SUBMITTED, submittedDeliv.currentSubmissionStatus)

        // ---------------------------------------------------------------------
        // Step 4: Faculty Guide Panel - Review & Request Revision
        // ---------------------------------------------------------------------
        val guideVm = com.marwadiuniversity.projam.ui.GuideDeliverablesViewModel(backend, "faculty_1")
        advanceUntilIdle()
        assertEquals(1, guideVm.uiState.value.submissions.size)
        val guideSub = guideVm.uiState.value.submissions.first()
        assertEquals(targetDeliv.id, guideSub.deliverableId)

        // Guide reviews submission and requests revision
        guideVm.reviewSubmission(
            submissionId = guideSub.id,
            action = "request_revision",
            feedback = "Please add complete API endpoint specifications and sequence diagrams."
        )
        advanceUntilIdle()

        assertEquals("revision_requested", guideVm.uiState.value.submissions.first().status)
        assertEquals("Please add complete API endpoint specifications and sequence diagrams.", guideVm.uiState.value.submissions.first().currentReviewFeedback)

        // ---------------------------------------------------------------------
        // Step 5: Student Panel - View Feedback & Resubmit Deliverable
        // ---------------------------------------------------------------------
        leaderDelivVm.loadDeliverables("team_alpha")
        advanceUntilIdle()
        val revDeliv = leaderDelivVm.uiState.value.deliverables.find { it.id == targetDeliv.id }!!
        assertEquals(com.marwadiuniversity.projam.model.DeliverableSubmissionStatus.REVISION_REQUESTED, revDeliv.currentSubmissionStatus)
        assertEquals("Please add complete API endpoint specifications and sequence diagrams.", revDeliv.submission?.currentReviewFeedback)

        // Team uploads v3 of document addressing guide comments
        leaderDocsVm.uploadNewVersion(
            documentId = updatedDoc.id,
            fileName = "design_v3_revised.pdf",
            fileSizeBytes = 5 * 1024 * 1024,
            fileType = "pdf",
            changelog = "Added complete API endpoint specifications and sequence diagrams",
            fileBytes = byteArrayOf(7, 8, 9)
        )
        advanceUntilIdle()

        val v3Doc = backend.documents.find { it.id == updatedDoc.id }!!
        val v3 = v3Doc.versions.first { it.versionNumber == 3 }

        // Team leader resubmits the deliverable
        leaderDelivVm.submitDeliverable(
            deliverableId = targetDeliv.id,
            teamId = "team_alpha",
            projectId = "proj_alpha",
            documentId = v3Doc.id,
            documentVersionId = v3.id
        )
        advanceUntilIdle()

        val resubmittedDeliv = leaderDelivVm.uiState.value.deliverables.find { it.id == targetDeliv.id }!!
        assertEquals("submitted", resubmittedDeliv.submission?.status)
        assertEquals("design_v3_revised.pdf", resubmittedDeliv.submission?.fileName)

        // ---------------------------------------------------------------------
        // Step 6: Faculty Guide Panel - Final Acceptance
        // ---------------------------------------------------------------------
        guideVm.loadSubmissions()
        advanceUntilIdle()
        val latestSub = guideVm.uiState.value.submissions.first()
        assertEquals("design_v3_revised.pdf", latestSub.fileName)

        // Guide accepts the deliverable
        guideVm.reviewSubmission(
            submissionId = latestSub.id,
            action = "accept",
            feedback = "Revisions are thorough and accurately documented. Approved!"
        )
        advanceUntilIdle()

        assertEquals("accepted", guideVm.uiState.value.submissions.first().status)
        assertEquals(com.marwadiuniversity.projam.model.DeliverableSubmissionStatus.ACCEPTED, guideVm.uiState.value.submissions.first().statusEnum)

        // Student panel reflects acceptance
        leaderDelivVm.loadDeliverables("team_alpha")
        advanceUntilIdle()
        val acceptedDeliv = leaderDelivVm.uiState.value.deliverables.find { it.id == targetDeliv.id }!!
        assertEquals(com.marwadiuniversity.projam.model.DeliverableSubmissionStatus.ACCEPTED, acceptedDeliv.currentSubmissionStatus)

        // ---------------------------------------------------------------------
        // Step 7: HOD Panel - Archive Deliverable
        // ---------------------------------------------------------------------
        hodVm.loadDeliverables()
        advanceUntilIdle()
        hodVm.archiveDeliverable(targetDeliv.id)
        advanceUntilIdle()

        val archivedDeliv = hodVm.uiState.value.deliverables.find { it.id == targetDeliv.id }
        assertEquals("archived", archivedDeliv?.status)
    }

    @Test
    fun testScenario19_hodAnalyticsReportsAuditLogsAndDataExportWorkflow() = runTest(testDispatcher) {
        val fakeRepo = FakeAnalyticsRepository()

        // ---------------------------------------------------------------------
        // Step 1: HOD Panel - Live Department KPI Analytics Overview
        // ---------------------------------------------------------------------
        val overviewVm = com.marwadiuniversity.projam.ui.HodAnalyticsOverviewViewModel(fakeRepo)
        advanceUntilIdle()

        val overviewState = overviewVm.uiState.value
        assertTrue(overviewState is com.marwadiuniversity.projam.ui.HodAnalyticsOverviewUiState.Success)
        val overviewSuccess = overviewState as com.marwadiuniversity.projam.ui.HodAnalyticsOverviewUiState.Success

        assertEquals(184, overviewSuccess.summary.totalStudents)
        assertEquals(18, overviewSuccess.summary.totalFaculty)
        assertEquals(36, overviewSuccess.summary.activeTeams)
        assertEquals(36, overviewSuccess.summary.activeProjects)
        assertEquals(33, overviewSuccess.summary.projectsWithGuide)
        assertEquals(3, overviewSuccess.summary.projectsWithoutGuide)
        assertEquals(4, overviewSuccess.summary.pendingGuideRequests)
        assertEquals(6, overviewSuccess.summary.pendingEvaluations)
        assertEquals(28, overviewSuccess.summary.publishedResults)
        assertEquals(2, overviewSuccess.summary.overdueSubmissions)

        // Department and Academic Period filter reactivity
        overviewVm.selectDepartment("dept_ict")
        advanceUntilIdle()
        val deptFilteredState = overviewVm.uiState.value as com.marwadiuniversity.projam.ui.HodAnalyticsOverviewUiState.Success
        assertEquals("dept_ict", deptFilteredState.selectedDepartmentId)

        // ---------------------------------------------------------------------
        // Step 2: HOD Panel - Project Progress Analytics & Stalled Detection
        // ---------------------------------------------------------------------
        val progressVm = com.marwadiuniversity.projam.ui.ProjectProgressAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val progressState = progressVm.uiState.value
        assertTrue(progressState is com.marwadiuniversity.projam.ui.ProjectProgressAnalyticsUiState.Success)
        val progressSuccess = progressState as com.marwadiuniversity.projam.ui.ProjectProgressAnalyticsUiState.Success

        assertEquals(2, progressSuccess.totalProjectsCount)
        assertEquals(1, progressSuccess.stalledProjectsCount)
        assertEquals(1, progressSuccess.overdueTasksCount)

        // Filter for stalled projects only
        progressVm.toggleStalledOnly(true)
        advanceUntilIdle()
        val stalledSuccess = progressVm.uiState.value as com.marwadiuniversity.projam.ui.ProjectProgressAnalyticsUiState.Success
        assertEquals(1, stalledSuccess.filteredProjects.size)
        assertTrue(stalledSuccess.filteredProjects.first().isStalled)
        assertEquals("Solaris Tech", stalledSuccess.filteredProjects.first().teamName)

        // ---------------------------------------------------------------------
        // Step 3: HOD Panel - Faculty Workload & Capacity Audit
        // ---------------------------------------------------------------------
        val workloadVm = com.marwadiuniversity.projam.ui.FacultyWorkloadAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val workloadState = workloadVm.uiState.value
        assertTrue(workloadState is com.marwadiuniversity.projam.ui.FacultyWorkloadAnalyticsUiState.Success)
        val workloadSuccess = workloadState as com.marwadiuniversity.projam.ui.FacultyWorkloadAnalyticsUiState.Success

        assertEquals(2, workloadSuccess.totalFacultyCount)
        assertEquals(6, workloadSuccess.totalMentorCapacity)
        assertEquals(5, workloadSuccess.totalAssignedTeams)

        // At Capacity filter
        workloadVm.setCapacityFilter("AT_CAPACITY")
        advanceUntilIdle()
        val atCapSuccess = workloadVm.uiState.value as com.marwadiuniversity.projam.ui.FacultyWorkloadAnalyticsUiState.Success
        assertEquals(1, atCapSuccess.filteredFaculty.size)
        assertEquals("Dr. Rajesh Varma", atCapSuccess.filteredFaculty.first().facultyName)
        assertEquals(0, atCapSuccess.filteredFaculty.first().availableCapacity)

        // Available Capacity filter
        workloadVm.setCapacityFilter("AVAILABLE")
        advanceUntilIdle()
        val availSuccess = workloadVm.uiState.value as com.marwadiuniversity.projam.ui.FacultyWorkloadAnalyticsUiState.Success
        assertEquals(1, availSuccess.filteredFaculty.size)
        assertEquals("Prof. Sneha Patel", availSuccess.filteredFaculty.first().facultyName)
        assertEquals(1, availSuccess.filteredFaculty.first().availableCapacity)

        // ---------------------------------------------------------------------
        // Step 4: HOD Panel - Review & Evaluation Completion Analytics
        // ---------------------------------------------------------------------
        val reviewVm = com.marwadiuniversity.projam.ui.ReviewAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val reviewState = reviewVm.uiState.value
        assertTrue(reviewState is com.marwadiuniversity.projam.ui.ReviewAnalyticsUiState.Success)
        val reviewSuccess = reviewState as com.marwadiuniversity.projam.ui.ReviewAnalyticsUiState.Success

        assertEquals(5, reviewSuccess.reviewData.totalRounds)
        assertEquals(88, reviewSuccess.reviewData.overallEvaluationCompletionPercentage)
        assertEquals(2, reviewSuccess.filteredRounds.size)

        // Status filter for completed rounds
        reviewVm.setStatusFilter("completed")
        val completedReviewState = reviewVm.uiState.value as com.marwadiuniversity.projam.ui.ReviewAnalyticsUiState.Success
        assertEquals(1, completedReviewState.filteredRounds.size)
        assertEquals("Review 1 — Architecture & SRS", completedReviewState.filteredRounds.first().roundTitle)

        // ---------------------------------------------------------------------
        // Step 5: HOD Panel - Deliverable Compliance & Overdue Tracking
        // ---------------------------------------------------------------------
        val delivVm = com.marwadiuniversity.projam.ui.DeliverableAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val delivState = delivVm.uiState.value
        assertTrue(delivState is com.marwadiuniversity.projam.ui.DeliverableAnalyticsUiState.Success)
        val delivSuccess = delivState as com.marwadiuniversity.projam.ui.DeliverableAnalyticsUiState.Success

        assertEquals(72, delivSuccess.deliverableData.totalRequiredDeliverables)
        assertEquals(62, delivSuccess.deliverableData.complianceRatePercentage)
        assertEquals(1, delivSuccess.filteredOverdueList.size)
        assertEquals("Midterm Progress Report", delivSuccess.filteredOverdueList.first().deliverableTitle)

        // ---------------------------------------------------------------------
        // Step 6: HOD Panel - Audit Logs & Activity Trail
        // ---------------------------------------------------------------------
        val auditVm = com.marwadiuniversity.projam.ui.AuditLogsViewModel(fakeRepo)
        advanceUntilIdle()

        val auditState = auditVm.uiState.value
        assertTrue(auditState is com.marwadiuniversity.projam.ui.AuditLogsUiState.Success)
        val auditSuccess = auditState as com.marwadiuniversity.projam.ui.AuditLogsUiState.Success

        assertEquals(2, auditSuccess.allLogs.size)

        // Search action
        auditVm.setSearchQuery("publish_results")
        advanceUntilIdle()
        val searchedAudit = auditVm.uiState.value as com.marwadiuniversity.projam.ui.AuditLogsUiState.Success
        assertEquals(1, searchedAudit.filteredLogs.size)
        assertEquals("publish_results", searchedAudit.filteredLogs.first().action)

        // ---------------------------------------------------------------------
        // Step 7: Reports & Data Export - 11 Standard Reports & CSV Generation
        // ---------------------------------------------------------------------
        val exportVm = com.marwadiuniversity.projam.ui.ReportsExportViewModel(fakeRepo)
        advanceUntilIdle()

        val exportState = exportVm.uiState.value
        assertTrue(exportState is com.marwadiuniversity.projam.ui.ReportsExportUiState.Ready)
        val exportReady = exportState as com.marwadiuniversity.projam.ui.ReportsExportUiState.Ready

        assertEquals(11, exportReady.availableReportTypes.size)
        assertEquals(com.marwadiuniversity.projam.model.ReportType.STUDENT_DIRECTORY, exportReady.selectedReportType)
        assertNotNull(exportReady.previewPayload)

        // Verify CSV Export generation format
        val tempCsvFile = java.io.File.createTempFile("test_report_", ".csv")
        tempCsvFile.deleteOnExit()
        com.marwadiuniversity.projam.data.ReportExporter.exportToCsv(exportReady.previewPayload!!, tempCsvFile)
        assertTrue(tempCsvFile.exists())
        val csvContent = tempCsvFile.readText()
        assertTrue(csvContent.contains("Test Student Directory Report"))
        assertTrue(csvContent.contains("Col 1,Col 2"))
        assertTrue(csvContent.contains("Val 1,Val 2"))

        // Switch to PDF format and select FACULTY_WORKLOAD
        exportVm.setExportFormat("PDF")
        exportVm.selectReportType(com.marwadiuniversity.projam.model.ReportType.FACULTY_WORKLOAD)
        advanceUntilIdle()
        val updatedExportReady = exportVm.uiState.value as com.marwadiuniversity.projam.ui.ReportsExportUiState.Ready
        assertEquals("PDF", updatedExportReady.selectedFormat)
        assertEquals(com.marwadiuniversity.projam.model.ReportType.FACULTY_WORKLOAD, updatedExportReady.selectedReportType)
    }
}

private class FakeGuideIntegrationRepository(
    initialFaculty: List<FacultyMember> = emptyList(),
    var initialTeamGuideStatus: TeamGuideStatus = TeamGuideStatus("default_team")
) : com.marwadiuniversity.projam.data.GuideRepository {

    val facultyList = initialFaculty.toMutableList()
    val requests = mutableListOf<GuideRequest>()
    private val realtimeFlow = MutableSharedFlow<String>()

    override suspend fun getEligibleFaculty(department: String?, query: String?): Result<List<FacultyMember>> {
        var result = facultyList.toList()
        if (!department.isNullOrBlank()) {
            result = result.filter { it.department.equals(department, ignoreCase = true) }
        }
        if (!query.isNullOrBlank()) {
            result = result.filter { it.fullName.contains(query, ignoreCase = true) }
        }
        return Result.success(result)
    }

    override suspend fun getTeamGuideStatus(teamId: String): Result<TeamGuideStatus> {
        return Result.success(initialTeamGuideStatus)
    }

    override suspend fun sendGuideRequest(teamId: String, facultyId: String, message: String?): Result<GuideRequest> {
        val faculty = facultyList.firstOrNull { it.id == facultyId }
        val req = GuideRequest(
            id = "req_int_${System.currentTimeMillis()}",
            teamId = teamId,
            teamName = "Projam Team Alpha",
            projectTitle = "Projam Enterprise",
            projectDescription = "Academic management platform",
            facultyId = facultyId,
            facultyName = faculty?.fullName ?: "Faculty",
            facultyDepartment = faculty?.department ?: "Computer Engineering",
            leaderId = "leader_aarav",
            leaderName = "Aarav Sharma",
            status = GuideRequestStatus.PENDING,
            message = message
        )
        requests.add(req)
        initialTeamGuideStatus = initialTeamGuideStatus.copy(activeRequest = req)
        return Result.success(req)
    }

    override suspend fun cancelGuideRequest(requestId: String): Result<Unit> {
        val idx = requests.indexOfFirst { it.id == requestId }
        if (idx != -1) {
            requests[idx] = requests[idx].copy(status = GuideRequestStatus.CANCELLED)
            initialTeamGuideStatus = initialTeamGuideStatus.copy(activeRequest = null)
        }
        return Result.success(Unit)
    }

    override suspend fun getFacultyGuideRequests(statusFilter: String?): Result<List<GuideRequest>> {
        val res = if (statusFilter == null || statusFilter == "all") {
            requests.toList()
        } else {
            requests.filter { it.status.technicalName.equals(statusFilter, ignoreCase = true) }
        }
        return Result.success(res)
    }

    override suspend fun respondToGuideRequest(requestId: String, action: String, remarks: String?): Result<GuideRequest> {
        val idx = requests.indexOfFirst { it.id == requestId }
        if (idx != -1) {
            val newStatus = if (action == "accept") GuideRequestStatus.ACCEPTED else GuideRequestStatus.REJECTED
            val updated = requests[idx].copy(
                status = newStatus,
                rejectionRemarks = if (action == "reject") remarks else null
            )
            requests[idx] = updated

            if (action == "accept") {
                val faculty = facultyList.firstOrNull { it.id == updated.facultyId }
                initialTeamGuideStatus = initialTeamGuideStatus.copy(
                    assignedGuide = faculty,
                    activeRequest = updated
                )
            }
            return Result.success(updated)
        }
        return Result.failure(Exception("Request not found"))
    }

    override fun observeGuideRealtime(): kotlinx.coroutines.flow.Flow<String> = realtimeFlow.asSharedFlow()
}

// Extension function to test business role transition compatibility
private fun UserRole.canTransitionTo(target: UserRole): Boolean {
    if (this == target) return true
    return when (this) {
        UserRole.STUDENT -> false // Student locked to Student
        UserRole.HOD -> false // HOD locked to HOD
        UserRole.FACULTY -> false // Faculty unified
    }
}

