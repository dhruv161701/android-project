package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.FacultyRepository
import com.marwadiuniversity.projam.model.AssignedProject
import com.marwadiuniversity.projam.model.FacultyDashboardOverview
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.MeetingRecord
import com.marwadiuniversity.projam.model.ProjectMonitoringDetails
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import com.marwadiuniversity.projam.model.TeamMember
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.FacultyDashboardViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FacultyDashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeFacultyRepository: FakeFacultyRepository
    private lateinit var viewModel: FacultyDashboardViewModel

    private val facultyUser = UserProfile(
        id = "fac_1",
        name = "Dr. Rajesh Varma",
        email = "rajesh.varma@marwadieducation.edu.in",
        avatarUrl = null,
        role = UserRole.GUIDE_FACULTY,
        isProfileConfirmed = true
    )

    private val sampleProject1 = AssignedProject(
        projectId = "proj_1",
        teamId = "team_1",
        title = "AI Health Diagnostics",
        description = "Automated chest X-ray disease detection system",
        status = "in_progress",
        teamName = "HealthAI",
        leaderId = "student_1",
        leaderName = "Aarav Sharma",
        members = listOf(
            TeamMember(id = "m1", teamId = "team_1", userId = "student_1", role = "leader", fullName = "Aarav Sharma", email = "aarav@test.com"),
            TeamMember(id = "m2", teamId = "team_1", userId = "student_2", role = "member", fullName = "Diya Patel", email = "diya@test.com")
        ),
        memberCount = 2,
        todoCount = 1,
        inProgressCount = 2,
        completedCount = 3,
        totalTasks = 6,
        completionPercentage = 50,
        createdAt = "2026-03-01T10:00:00Z"
    )

    private val sampleProject2 = AssignedProject(
        projectId = "proj_2",
        teamId = "team_2",
        title = "Autonomous Drone Fleet",
        description = "Coordinated search and rescue drone system",
        status = "completed",
        teamName = "AeroRobotics",
        leaderId = "student_3",
        leaderName = "Kavya Desai",
        members = listOf(
            TeamMember(id = "m3", teamId = "team_2", userId = "student_3", role = "leader", fullName = "Kavya Desai", email = "kavya@test.com")
        ),
        memberCount = 1,
        todoCount = 0,
        inProgressCount = 0,
        completedCount = 8,
        totalTasks = 8,
        completionPercentage = 100,
        createdAt = "2026-02-15T10:00:00Z"
    )

    private val sampleOverview = FacultyDashboardOverview(
        totalAssignedTeams = 2,
        totalActiveProjects = 1,
        projectsNearingCompletion = 1,
        totalMeetingsCount = 3,
        assignedProjects = listOf(sampleProject1, sampleProject2),
        recentMeetings = emptyList()
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeAuthRepository = FakeAuthRepository()
        fakeAuthRepository.currentUser = facultyUser
        fakeFacultyRepository = FakeFacultyRepository(
            initialOverview = sampleOverview,
            initialProjects = listOf(sampleProject1, sampleProject2)
        )
        viewModel = FacultyDashboardViewModel(fakeAuthRepository, fakeFacultyRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialDashboardLoad_populatesMetricsAndProjects() = runTest(testDispatcher) {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse("Loading should complete", state.isLoading)
        assertNotNull("Overview should be loaded", state.overview)
        assertEquals(2, state.overview.totalAssignedTeams)
        assertEquals(1, state.overview.totalActiveProjects)
        assertEquals(1, state.overview.projectsNearingCompletion)
        assertEquals(2, state.filteredProjects.size)
        assertEquals("fac_1", state.facultyProfile?.id)
    }

    @Test
    fun testSearchQuery_filtersProjectsByTitleAndTeamName() = runTest(testDispatcher) {
        advanceUntilIdle()

        // Search by project title
        viewModel.searchAssignedProjects("Health")
        advanceUntilIdle()

        val state1 = viewModel.uiState.value
        assertEquals(1, state1.filteredProjects.size)
        assertEquals("AI Health Diagnostics", state1.filteredProjects.first().title)

        // Search by team name
        viewModel.searchAssignedProjects("AeroRobotics")
        advanceUntilIdle()

        val state2 = viewModel.uiState.value
        assertEquals(1, state2.filteredProjects.size)
        assertEquals("Autonomous Drone Fleet", state2.filteredProjects.first().title)

        // Search non-matching query
        viewModel.searchAssignedProjects("NonExistent")
        advanceUntilIdle()

        val state3 = viewModel.uiState.value
        assertTrue("No projects match", state3.filteredProjects.isEmpty())

        // Clear search
        viewModel.searchAssignedProjects("")
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.filteredProjects.size)
    }

    @Test
    fun testStatusFilter_filtersProjectsCorrectly() = runTest(testDispatcher) {
        advanceUntilIdle()

        // Filter by In Progress
        viewModel.filterByStatus("In Progress")
        advanceUntilIdle()

        val inProgressState = viewModel.uiState.value
        assertEquals(1, inProgressState.filteredProjects.size)
        assertEquals("in_progress", inProgressState.filteredProjects.first().status)

        // Filter by Completed
        viewModel.filterByStatus("Completed")
        advanceUntilIdle()

        val completedState = viewModel.uiState.value
        assertEquals(1, completedState.filteredProjects.size)
        assertEquals("completed", completedState.filteredProjects.first().status)

        // Reset filter
        viewModel.filterByStatus("All")
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.filteredProjects.size)
    }

    @Test
    fun testSelectProjectForMonitoring_loadsMonitoringDetails() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.loadProjectMonitoringDetails("proj_1")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull("Monitoring details should be loaded", state.selectedProjectDetails)
        assertEquals("AI Health Diagnostics", state.selectedProjectDetails?.project?.title)
        assertEquals(2, state.selectedProjectDetails?.taskCards?.size)

        // Clear selection
        viewModel.clearSelectedProject()
        assertNull(viewModel.uiState.value.selectedProjectDetails)
    }

    @Test
    fun testDashboardLoadFailure_setsErrorMessage() = runTest(testDispatcher) {
        fakeFacultyRepository.shouldFailOverview = true

        viewModel.loadDashboard()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("Network error"))

        // Clear error
        viewModel.clearErrorMessage()
        assertNull(viewModel.uiState.value.errorMessage)
    }
}

class FakeFacultyRepository(
    var initialOverview: FacultyDashboardOverview,
    var initialProjects: List<AssignedProject> = emptyList(),
    var initialRecords: MutableList<MeetingRecord> = mutableListOf()
) : FacultyRepository {

    var shouldFailOverview: Boolean = false
    var shouldFailRecords: Boolean = false
    val realtimeFlow = MutableSharedFlow<String>(replay = 1)

    override suspend fun getFacultyDashboardOverview(): Result<FacultyDashboardOverview> {
        if (shouldFailOverview) return Result.failure(Exception("Network error fetching overview"))
        return Result.success(initialOverview)
    }

    override suspend fun getAssignedProjects(query: String?, status: String?): Result<List<AssignedProject>> {
        var list = initialProjects
        if (!query.isNullOrBlank()) {
            list = list.filter { it.title.contains(query, ignoreCase = true) || it.teamName.contains(query, ignoreCase = true) }
        }
        if (!status.isNullOrBlank() && status != "all" && status != "All") {
            val s = status.lowercase().replace(" ", "_")
            list = list.filter { it.status.equals(s, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun getProjectMonitoringDetails(projectId: String): Result<ProjectMonitoringDetails> {
        val proj = initialProjects.firstOrNull { it.projectId == projectId }
            ?: return Result.failure(Exception("Project not found"))
        val tasks = listOf(
            KanbanTask(
                id = "task_1",
                boardId = "board_1",
                teamId = proj.teamId,
                title = "Dataset Annotation",
                description = "Annotate 500 scans",
                status = TaskStatus.COMPLETED.technicalName,
                priority = TaskPriority.HIGH.technicalName,
                assignedTo = "student_1",
                assigneeName = "Aarav Sharma",
                dueDate = null,
                createdAt = "2026-03-01T12:00:00Z"
            ),
            KanbanTask(
                id = "task_2",
                boardId = "board_1",
                teamId = proj.teamId,
                title = "Model Training",
                description = "Fine-tune ResNet-50",
                status = TaskStatus.IN_PROGRESS.technicalName,
                priority = TaskPriority.HIGH.technicalName,
                assignedTo = "student_2",
                assigneeName = "Diya Patel",
                dueDate = null,
                createdAt = "2026-03-02T12:00:00Z"
            )
        )
        val records = initialRecords.filter { it.teamId == proj.teamId }
        return Result.success(ProjectMonitoringDetails(proj, tasks, records))
    }

    override suspend fun getTeamMeetingRecords(teamId: String): Result<List<MeetingRecord>> {
        if (shouldFailRecords) return Result.failure(Exception("Network error fetching records"))
        val list = initialRecords.filter { it.teamId == teamId }.sortedByDescending { it.meetingDate }
        return Result.success(list)
    }

    override suspend fun createMeetingRecord(teamId: String, meetingDateIso: String, notes: String): Result<MeetingRecord> {
        val newRecord = MeetingRecord(
            id = "rec_${System.currentTimeMillis()}",
            teamId = teamId,
            projectId = "proj_1",
            facultyId = "fac_1",
            facultyName = "Dr. Rajesh Varma",
            meetingDate = meetingDateIso,
            notes = notes,
            createdAt = meetingDateIso,
            updatedAt = meetingDateIso
        )
        initialRecords.add(0, newRecord)
        return Result.success(newRecord)
    }

    override suspend fun updateMeetingRecord(recordId: String, meetingDateIso: String, notes: String): Result<MeetingRecord> {
        val idx = initialRecords.indexOfFirst { it.id == recordId }
        if (idx != -1) {
            val updated = initialRecords[idx].copy(
                meetingDate = meetingDateIso,
                notes = notes,
                updatedAt = "2026-03-10T15:00:00Z"
            )
            initialRecords[idx] = updated
            return Result.success(updated)
        }
        return Result.failure(Exception("Record not found"))
    }

    override suspend fun deleteMeetingRecord(recordId: String): Result<Unit> {
        val removed = initialRecords.removeIf { it.id == recordId }
        if (removed) return Result.success(Unit)
        return Result.failure(Exception("Record not found"))
    }

    override fun observeFacultyRealtime(teamId: String?): Flow<String> = realtimeFlow.asSharedFlow()
}
