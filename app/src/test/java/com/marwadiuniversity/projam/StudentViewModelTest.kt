package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.StudentRepository
import com.marwadiuniversity.projam.model.EligibleStudent
import com.marwadiuniversity.projam.model.Project
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.Team
import com.marwadiuniversity.projam.model.TeamInvitation
import com.marwadiuniversity.projam.model.TeamMember
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.CreateTeamUiState
import com.marwadiuniversity.projam.ui.InvitationsUiState
import com.marwadiuniversity.projam.ui.InviteMembersUiState
import com.marwadiuniversity.projam.ui.MemberActionUiState
import com.marwadiuniversity.projam.ui.SendInviteUiState
import com.marwadiuniversity.projam.ui.StudentDashboardUiState
import com.marwadiuniversity.projam.ui.StudentViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudentViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeStudentRepository: FakeStudentRepository
    private lateinit var viewModel: StudentViewModel

    private val testStudent = UserProfile(
        id = "student_101",
        name = "Dhruv Javiya",
        email = "dhruv@gmail.com",
        avatarUrl = "https://example.com/avatar.jpg",
        role = UserRole.STUDENT,
        isProfileConfirmed = true
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeAuthRepository = FakeAuthRepository()
        fakeAuthRepository.currentUser = testStudent
        fakeAuthRepository.activeRole = UserRole.STUDENT
        fakeAuthRepository.isConfirmed = true

        fakeStudentRepository = FakeStudentRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): StudentViewModel {
        return StudentViewModel(fakeAuthRepository, fakeStudentRepository).also {
            viewModel = it
            testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    // 1. Initial load when student has no team -> emits NoTeam
    @Test
    fun test1_initialLoad_noTeam_emitsNoTeamState() = runTest(testDispatcher) {
        fakeStudentRepository.teamDetailsResult = Result.success(null)

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.dashboardState.value
        assertTrue("Expected NoTeam state but was $state", state is StudentDashboardUiState.NoTeam)
        val noTeam = state as StudentDashboardUiState.NoTeam
        assertEquals("Dhruv Javiya", noTeam.student.name)
        assertEquals(0, noTeam.pendingInvitationsCount)
    }

    // 2. Initial load when student has an existing team -> emits HasTeam
    @Test
    fun test2_initialLoad_hasTeam_emitsHasTeamState() = runTest(testDispatcher) {
        val details = createSampleTeamDetails()
        fakeStudentRepository.teamDetailsResult = Result.success(details)

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.dashboardState.value
        assertTrue("Expected HasTeam state but was $state", state is StudentDashboardUiState.HasTeam)
        val hasTeam = state as StudentDashboardUiState.HasTeam
        assertEquals("Team Alpha", hasTeam.teamDetails.team.name)
        assertEquals("Autonomous Drone", hasTeam.teamDetails.project.title)
        assertTrue(hasTeam.teamDetails.isLeader)
    }

    // 3. Initial load error -> emits Error state
    @Test
    fun test3_initialLoad_networkError_emitsErrorState() = runTest(testDispatcher) {
        fakeStudentRepository.teamDetailsResult = Result.failure(Exception("Network timeout"))

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.dashboardState.value
        assertTrue("Expected Error state but was $state", state is StudentDashboardUiState.Error)
        val errorState = state as StudentDashboardUiState.Error
        assertEquals("Network timeout", errorState.message)
    }

    // 4. Create team with blank team name -> emits validation error
    @Test
    fun test4_createTeam_blankTeamName_emitsValidationError() = runTest(testDispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.createTeam(teamName = "   ", projectTitle = "Valid Title", projectDescription = "Valid Desc")
        advanceUntilIdle()

        val state = vm.createTeamState.value
        assertTrue(state is CreateTeamUiState.Error)
        assertEquals("Team name cannot be empty.", (state as CreateTeamUiState.Error).message)
    }

    // 5. Create team with blank project title -> emits validation error
    @Test
    fun test5_createTeam_blankProjectTitle_emitsValidationError() = runTest(testDispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.createTeam(teamName = "Team Beta", projectTitle = "", projectDescription = "Valid Desc")
        advanceUntilIdle()

        val state = vm.createTeamState.value
        assertTrue(state is CreateTeamUiState.Error)
        assertEquals("Project title cannot be empty.", (state as CreateTeamUiState.Error).message)
    }

    // 6. Create team with blank project description -> emits validation error
    @Test
    fun test6_createTeam_blankProjectDescription_emitsValidationError() = runTest(testDispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.createTeam(teamName = "Team Beta", projectTitle = "Project Beta", projectDescription = "  ")
        advanceUntilIdle()

        val state = vm.createTeamState.value
        assertTrue(state is CreateTeamUiState.Error)
        assertEquals("Project description cannot be empty.", (state as CreateTeamUiState.Error).message)
    }

    // 7. Successful team creation -> updates createTeamState to Success and dashboardState to HasTeam
    @Test
    fun test7_createTeam_success_updatesBothStates() = runTest(testDispatcher) {
        val details = createSampleTeamDetails()
        fakeStudentRepository.createResult = Result.success(details)

        val vm = createViewModel()
        advanceUntilIdle()

        vm.createTeam(
            teamName = "Team Alpha",
            projectTitle = "Autonomous Drone",
            projectDescription = "Advanced drone system"
        )
        advanceUntilIdle()

        val createState = vm.createTeamState.value
        assertTrue(createState is CreateTeamUiState.Success)
        assertEquals("Team Alpha", (createState as CreateTeamUiState.Success).teamDetails.team.name)

        val dashState = vm.dashboardState.value
        assertTrue(dashState is StudentDashboardUiState.HasTeam)
        assertEquals("Team Alpha", (dashState as StudentDashboardUiState.HasTeam).teamDetails.team.name)
    }

    // 8. Create team failure (e.g. user already belongs to an active team)
    @Test
    fun test8_createTeam_serverError_emitsError() = runTest(testDispatcher) {
        fakeStudentRepository.createResult = Result.failure(
            IllegalStateException("A student can belong to only one active team at a time.")
        )

        val vm = createViewModel()
        advanceUntilIdle()

        vm.createTeam(
            teamName = "Team Beta",
            projectTitle = "Beta Title",
            projectDescription = "Beta Desc"
        )
        advanceUntilIdle()

        val createState = vm.createTeamState.value
        assertTrue(createState is CreateTeamUiState.Error)
        assertTrue((createState as CreateTeamUiState.Error).message.contains("only one active team"))
    }

    // 9. Reset create team state -> returns to Idle
    @Test
    fun test9_resetCreateTeamState_returnsToIdle() = runTest(testDispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.createTeam("", "", "")
        advanceUntilIdle()
        assertTrue(vm.createTeamState.value is CreateTeamUiState.Error)

        vm.resetCreateTeamState()
        assertEquals(CreateTeamUiState.Idle, vm.createTeamState.value)
    }

    // 10. StudentTeamDetails JSON roundtrip
    @Test
    fun test10_studentTeamDetails_jsonSerializationRoundtrip() {
        val original = createSampleTeamDetails()
        val jsonStr = original.toJsonString()
        assertNotNull(jsonStr)
        assertTrue(jsonStr.contains("Team Alpha"))
        assertTrue(jsonStr.contains("Autonomous Drone"))

        val restored = StudentTeamDetails.fromJsonString(jsonStr)
        assertEquals(original.team.id, restored.team.id)
        assertEquals(original.team.name, restored.team.name)
        assertEquals(original.project.title, restored.project.title)
        assertEquals(original.project.description, restored.project.description)
        assertEquals(original.isLeader, restored.isLeader)
        assertEquals(1, restored.members.size)
        assertEquals("Dhruv Javiya", restored.members[0].fullName)
        assertEquals("leader", restored.members[0].role)
        assertTrue(restored.members[0].isLeader)
    }

    // 11. Search students with valid query -> returns Results state
    @Test
    fun test11_searchStudents_returnsResults() = runTest(testDispatcher) {
        val candidate = EligibleStudent(
            id = "student_202",
            fullName = "Aarav Sharma",
            email = "aarav@marwadiuniversity.ac.in",
            avatarUrl = null,
            hasActiveTeam = false,
            isInvitedToTeam = false
        )
        fakeStudentRepository.searchResults = Result.success(listOf(candidate))

        val vm = createViewModel()
        advanceUntilIdle()

        vm.searchStudents("Aarav", "team_alpha_1")
        advanceUntilIdle()

        val state = vm.inviteMembersState.value
        assertTrue(state is InviteMembersUiState.Results)
        val results = state as InviteMembersUiState.Results
        assertEquals("Aarav", results.query)
        assertEquals(1, results.students.size)
        assertEquals("Aarav Sharma", results.students[0].fullName)
        assertTrue(results.students[0].canBeInvited)
    }

    // 12. Search students with no match -> returns Empty state
    @Test
    fun test12_searchStudents_emptyResults() = runTest(testDispatcher) {
        fakeStudentRepository.searchResults = Result.success(emptyList())

        val vm = createViewModel()
        advanceUntilIdle()

        vm.searchStudents("NonExistent", "team_alpha_1")
        advanceUntilIdle()

        val state = vm.inviteMembersState.value
        assertTrue(state is InviteMembersUiState.Empty)
    }

    // 13. Send invitation successfully -> updates sendInviteState and marks invited in search results
    @Test
    fun test13_sendInvitation_success() = runTest(testDispatcher) {
        val student = EligibleStudent(
            id = "student_202",
            fullName = "Aarav Sharma",
            email = "aarav@marwadiuniversity.ac.in",
            hasActiveTeam = false,
            isInvitedToTeam = false
        )
        fakeStudentRepository.searchResults = Result.success(listOf(student))
        fakeStudentRepository.sendInvitationResult = Result.success(
            TeamInvitation(
                id = "inv_1",
                teamId = "team_alpha_1",
                teamName = "Team Alpha",
                projectTitle = "Autonomous Drone",
                senderId = "student_101",
                senderName = "Dhruv Javiya",
                recipientId = "student_202",
                status = "pending"
            )
        )

        val vm = createViewModel()
        advanceUntilIdle()

        vm.searchStudents("Aarav", "team_alpha_1")
        advanceUntilIdle()

        vm.sendInvitation("team_alpha_1", student)
        advanceUntilIdle()

        val sendState = vm.sendInviteState.value
        assertTrue(sendState is SendInviteUiState.Success)
        assertEquals("Aarav Sharma", (sendState as SendInviteUiState.Success).studentName)

        val searchState = vm.inviteMembersState.value
        assertTrue(searchState is InviteMembersUiState.Results)
        val updatedStudent = (searchState as InviteMembersUiState.Results).students[0]
        assertTrue(updatedStudent.isInvitedToTeam)
        assertFalse(updatedStudent.canBeInvited)
    }

    // 14. Load received invitations -> Success with items
    @Test
    fun test14_loadReceivedInvitations_success() = runTest(testDispatcher) {
        val inv = TeamInvitation(
            id = "inv_1",
            teamId = "team_beta_2",
            teamName = "Team Beta",
            projectTitle = "AI Robotics",
            senderId = "student_999",
            senderName = "Leader Roy",
            recipientId = "student_101",
            status = "pending"
        )
        fakeStudentRepository.receivedInvitationsResult = Result.success(listOf(inv))

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadReceivedInvitations()
        advanceUntilIdle()

        val state = vm.invitationsState.value
        assertTrue(state is InvitationsUiState.Success)
        val list = (state as InvitationsUiState.Success).invitations
        assertEquals(1, list.size)
        assertEquals("Team Beta", list[0].teamName)
        assertTrue(list[0].isPending)
    }

    // 15. Accept invitation -> updates dashboard to HasTeam and emits MemberActionUiState.Success
    @Test
    fun test15_acceptInvitation_success() = runTest(testDispatcher) {
        val inv = TeamInvitation(
            id = "inv_1",
            teamId = "team_beta_2",
            teamName = "Team Beta",
            projectTitle = "AI Robotics",
            senderId = "student_999",
            senderName = "Leader Roy",
            recipientId = "student_101",
            status = "pending"
        )
        val newDetails = StudentTeamDetails(
            team = Team(id = "team_beta_2", name = "Team Beta", leaderId = "student_999"),
            project = Project(id = "p1", teamId = "team_beta_2", title = "AI Robotics", description = "Desc"),
            members = listOf(
                TeamMember(id = "m1", teamId = "team_beta_2", userId = "student_999", role = "leader", fullName = "Leader Roy"),
                TeamMember(id = "m2", teamId = "team_beta_2", userId = "student_101", role = "member", fullName = "Dhruv Javiya")
            ),
            isLeader = false
        )
        fakeStudentRepository.acceptInvitationResult = Result.success(newDetails)

        val vm = createViewModel()
        advanceUntilIdle()

        vm.acceptInvitation(inv)
        advanceUntilIdle()

        val actionState = vm.memberActionState.value
        assertTrue(actionState is MemberActionUiState.Success)

        val dashState = vm.dashboardState.value
        assertTrue(dashState is StudentDashboardUiState.HasTeam)
        assertEquals("Team Beta", (dashState as StudentDashboardUiState.HasTeam).teamDetails.team.name)
        assertFalse((dashState as StudentDashboardUiState.HasTeam).teamDetails.isLeader)
    }

    // 16. Reject invitation -> emits MemberActionUiState.Success and reloads invitations
    @Test
    fun test16_rejectInvitation_success() = runTest(testDispatcher) {
        val inv = TeamInvitation(
            id = "inv_1",
            teamId = "team_beta_2",
            teamName = "Team Beta",
            projectTitle = "AI Robotics",
            senderId = "student_999",
            senderName = "Leader Roy",
            recipientId = "student_101",
            status = "pending"
        )
        fakeStudentRepository.rejectInvitationResult = Result.success(Unit)

        val vm = createViewModel()
        advanceUntilIdle()

        vm.rejectInvitation(inv)
        advanceUntilIdle()

        val actionState = vm.memberActionState.value
        assertTrue(actionState is MemberActionUiState.Success)
        assertEquals("Invitation rejected.", (actionState as MemberActionUiState.Success).message)
    }

    // 17. Leader removes a member -> updates dashboard team details
    @Test
    fun test17_removeMember_success() = runTest(testDispatcher) {
        val memberToRemove = TeamMember(
            id = "m2",
            teamId = "team_alpha_1",
            userId = "student_202",
            role = "member",
            fullName = "Aarav Sharma"
        )
        val initialDetails = createSampleTeamDetails()
        val updatedDetails = initialDetails.copy(members = listOf(initialDetails.members[0]))
        fakeStudentRepository.removeMemberResult = Result.success(updatedDetails)

        val vm = createViewModel()
        advanceUntilIdle()

        vm.removeMember("team_alpha_1", memberToRemove)
        advanceUntilIdle()

        val actionState = vm.memberActionState.value
        assertTrue(actionState is MemberActionUiState.Success)

        val dashState = vm.dashboardState.value
        assertTrue(dashState is StudentDashboardUiState.HasTeam)
        assertEquals(1, (dashState as StudentDashboardUiState.HasTeam).teamDetails.members.size)
    }

    // 18. Member leaves team -> dashboard resets to NoTeam
    @Test
    fun test18_leaveTeam_success() = runTest(testDispatcher) {
        fakeStudentRepository.leaveTeamResult = Result.success(Unit)

        val vm = createViewModel()
        advanceUntilIdle()

        vm.leaveTeam("team_beta_2")
        advanceUntilIdle()

        val actionState = vm.memberActionState.value
        assertTrue(actionState is MemberActionUiState.Success)

        val dashState = vm.dashboardState.value
        assertTrue(dashState is StudentDashboardUiState.NoTeam)
    }

    private fun createSampleTeamDetails(): StudentTeamDetails {
        return StudentTeamDetails(
            team = Team(
                id = "team_alpha_1",
                name = "Team Alpha",
                leaderId = "student_101",
                createdAt = "2026-11-15T15:00:00Z"
            ),
            project = Project(
                id = "proj_alpha_1",
                teamId = "team_alpha_1",
                title = "Autonomous Drone",
                description = "Advanced mapping and inspection",
                status = "proposed",
                progressPercentage = 0
            ),
            members = listOf(
                TeamMember(
                    id = "member_1",
                    teamId = "team_alpha_1",
                    userId = "student_101",
                    role = "leader",
                    fullName = "Dhruv Javiya",
                    email = "dhruv@gmail.com",
                    avatarUrl = null,
                    isActive = true
                )
            ),
            isLeader = true
        )
    }
}

class FakeStudentRepository : StudentRepository {
    var teamDetailsResult: Result<StudentTeamDetails?> = Result.success(null)
    var createResult: Result<StudentTeamDetails>? = null
    var searchResults: Result<List<EligibleStudent>> = Result.success(emptyList())
    var sendInvitationResult: Result<TeamInvitation>? = null
    var receivedInvitationsResult: Result<List<TeamInvitation>> = Result.success(emptyList())
    var sentInvitationsResult: Result<List<TeamInvitation>> = Result.success(emptyList())
    var acceptInvitationResult: Result<StudentTeamDetails>? = null
    var rejectInvitationResult: Result<Unit> = Result.success(Unit)
    var removeMemberResult: Result<StudentTeamDetails>? = null
    var leaveTeamResult: Result<Unit> = Result.success(Unit)

    val realtimeFlow = MutableSharedFlow<String>(extraBufferCapacity = 16)

    override suspend fun getMyTeamDetails(): Result<StudentTeamDetails?> {
        return teamDetailsResult
    }

    override suspend fun createTeamAndProject(
        teamName: String,
        projectTitle: String,
        projectDescription: String
    ): Result<StudentTeamDetails> {
        return createResult ?: Result.failure(Exception("No create result configured"))
    }

    override suspend fun searchEligibleStudents(query: String, teamId: String): Result<List<EligibleStudent>> {
        return searchResults
    }

    override suspend fun sendTeamInvitation(
        teamId: String,
        recipientId: String,
        recipientEmail: String?,
        recipientName: String?
    ): Result<TeamInvitation> {
        return sendInvitationResult ?: Result.failure(Exception("No send result configured"))
    }

    override suspend fun getMyReceivedInvitations(): Result<List<TeamInvitation>> {
        return receivedInvitationsResult
    }

    override suspend fun getTeamSentInvitations(teamId: String): Result<List<TeamInvitation>> {
        return sentInvitationsResult
    }

    override suspend fun acceptTeamInvitation(invitationId: String): Result<StudentTeamDetails> {
        return acceptInvitationResult ?: Result.failure(Exception("No accept result configured"))
    }

    override suspend fun rejectTeamInvitation(invitationId: String): Result<Unit> {
        return rejectInvitationResult
    }

    override suspend fun removeTeamMember(teamId: String, memberUserId: String): Result<StudentTeamDetails> {
        return removeMemberResult ?: Result.failure(Exception("No remove result configured"))
    }

    override suspend fun leaveTeam(teamId: String): Result<Unit> {
        return leaveTeamResult
    }

    override fun observeRealtimeEvents(): Flow<String> {
        return realtimeFlow.asSharedFlow()
    }
}
