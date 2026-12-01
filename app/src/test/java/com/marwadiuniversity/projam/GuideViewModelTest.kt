package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.GuideRepository
import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.GuideRequestStatus
import com.marwadiuniversity.projam.model.TeamGuideStatus
import com.marwadiuniversity.projam.ui.GuideViewModel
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
class GuideViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeGuideRepository: FakeGuideRepository
    private lateinit var viewModel: GuideViewModel

    private val facultyMember1 = FacultyMember(
        id = "fac_1",
        fullName = "Dr. Rajesh Varma",
        email = "rajesh.varma@marwadieducation.edu.in",
        avatarUrl = null,
        department = "Computer Engineering",
        designation = "Associate Professor",
        cabinLocation = "Cabin CE-204",
        maxTeams = 3,
        activeTeamsCount = 1
    )

    private val facultyMember2 = FacultyMember(
        id = "fac_2",
        fullName = "Prof. Sneha Mehta",
        email = "sneha.mehta@marwadieducation.edu.in",
        avatarUrl = null,
        department = "Information Technology",
        designation = "Assistant Professor",
        cabinLocation = "Cabin IT-108",
        maxTeams = 3,
        activeTeamsCount = 3
    )

    private val testStatus = TeamGuideStatus(
        teamId = "team_101",
        assignedGuide = null,
        activeRequest = null,
        isLeader = true
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeGuideRepository = FakeGuideRepository().apply {
            facultyList = listOf(facultyMember1, facultyMember2)
            teamGuideStatus = testStatus
        }
        viewModel = GuideViewModel(fakeGuideRepository)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialDiscoveryLoad() = runTest(testDispatcher) {
        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.facultyList.size)
        assertEquals("team_101", state.teamGuideStatus?.teamId)
        assertTrue(state.teamGuideStatus?.isLeader == true)
        assertEquals(2, state.departments.size)
    }

    @Test
    fun testDepartmentFilter() = runTest(testDispatcher) {
        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()

        viewModel.filterByDepartment("Computer Engineering")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Computer Engineering", state.selectedDepartment)
        assertEquals(1, state.facultyList.size)
        assertEquals("Dr. Rajesh Varma", state.facultyList.first().fullName)
    }

    @Test
    fun testSearchFaculty() = runTest(testDispatcher) {
        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()

        viewModel.searchFaculty("Sneha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Sneha", state.searchQuery)
        assertEquals(1, state.facultyList.size)
        assertEquals("Prof. Sneha Mehta", state.facultyList.first().fullName)
    }

    @Test
    fun testSendGuideRequestSuccess() = runTest(testDispatcher) {
        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()

        viewModel.sendGuideRequest(facultyMember1, "Interested in your AI guidance")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isSubmittingRequest)
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Dr. Rajesh Varma"))
        assertNotNull(state.teamGuideStatus?.activeRequest)
        assertEquals("fac_1", state.teamGuideStatus?.activeRequest?.facultyId)
        assertEquals(GuideRequestStatus.PENDING, state.teamGuideStatus?.activeRequest?.status)
    }

    @Test
    fun testSendGuideRequestBlockedWhenAtCapacity() = runTest(testDispatcher) {
        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()

        viewModel.sendGuideRequest(facultyMember2, "Please guide our team")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isSubmittingRequest)
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("capacity"))
    }

    @Test
    fun testSendGuideRequestBlockedForNonLeader() = runTest(testDispatcher) {
        fakeGuideRepository.teamGuideStatus = testStatus.copy(isLeader = false)
        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()

        viewModel.sendGuideRequest(facultyMember1)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("leader"))
    }

    @Test
    fun testCancelPendingRequestSuccess() = runTest(testDispatcher) {
        val pendingRequest = GuideRequest(
            id = "req_1",
            teamId = "team_101",
            teamName = "Team Titans",
            projectTitle = "Campus Nav",
            projectDescription = "Navigation app",
            facultyId = "fac_1",
            facultyName = "Dr. Rajesh Varma",
            facultyDepartment = "Computer Engineering",
            leaderId = "leader_1",
            leaderName = "Aarav Sharma",
            status = GuideRequestStatus.PENDING
        )
        fakeGuideRepository.teamGuideStatus = testStatus.copy(activeRequest = pendingRequest)
        fakeGuideRepository.activeRequests.add(pendingRequest)

        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()

        viewModel.cancelPendingRequest()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isCancellingRequest)
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("cancelled"))
        assertNull(state.teamGuideStatus?.activeRequest)
    }

    @Test
    fun testClearMessages() = runTest(testDispatcher) {
        viewModel.loadGuideDiscovery("team_101")
        advanceUntilIdle()
        viewModel.sendGuideRequest(facultyMember1)
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.actionSuccessMessage)
        viewModel.clearMessages()
        assertNull(viewModel.uiState.value.actionSuccessMessage)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    private class FakeGuideRepository : GuideRepository {
        var facultyList: List<FacultyMember> = emptyList()
        var teamGuideStatus: TeamGuideStatus = TeamGuideStatus("team_101")
        val activeRequests = mutableListOf<GuideRequest>()
        private val realtimeFlow = MutableSharedFlow<String>()

        override suspend fun getEligibleFaculty(department: String?, query: String?): Result<List<FacultyMember>> {
            var filtered = facultyList
            if (!department.isNullOrBlank()) {
                filtered = filtered.filter { it.department.equals(department, ignoreCase = true) }
            }
            if (!query.isNullOrBlank()) {
                filtered = filtered.filter {
                    it.fullName.contains(query, ignoreCase = true) ||
                            it.department.contains(query, ignoreCase = true)
                }
            }
            return Result.success(filtered)
        }

        override suspend fun getTeamGuideStatus(teamId: String): Result<TeamGuideStatus> {
            return Result.success(teamGuideStatus)
        }

        override suspend fun sendGuideRequest(teamId: String, facultyId: String, message: String?): Result<GuideRequest> {
            val faculty = facultyList.firstOrNull { it.id == facultyId }
            val request = GuideRequest(
                id = "req_${System.currentTimeMillis()}",
                teamId = teamId,
                teamName = "Team Alpha",
                projectTitle = "Projam Platform",
                projectDescription = "Project management system",
                facultyId = facultyId,
                facultyName = faculty?.fullName ?: "Faculty Member",
                facultyDepartment = faculty?.department ?: "Computer Engineering",
                leaderId = "leader_user",
                leaderName = "Team Leader",
                status = GuideRequestStatus.PENDING,
                message = message
            )
            activeRequests.add(request)
            teamGuideStatus = teamGuideStatus.copy(activeRequest = request)
            return Result.success(request)
        }

        override suspend fun cancelGuideRequest(requestId: String): Result<Unit> {
            val index = activeRequests.indexOfFirst { it.id == requestId }
            if (index != -1) {
                activeRequests[index] = activeRequests[index].copy(status = GuideRequestStatus.CANCELLED)
                teamGuideStatus = teamGuideStatus.copy(activeRequest = null)
                return Result.success(Unit)
            }
            return Result.failure(Exception("Request not found"))
        }

        override suspend fun getFacultyGuideRequests(statusFilter: String?): Result<List<GuideRequest>> {
            val filtered = if (statusFilter == null || statusFilter == "all") {
                activeRequests
            } else {
                activeRequests.filter { it.status.technicalName.equals(statusFilter, ignoreCase = true) }
            }
            return Result.success(filtered)
        }

        override suspend fun respondToGuideRequest(requestId: String, action: String, remarks: String?): Result<GuideRequest> {
            val index = activeRequests.indexOfFirst { it.id == requestId }
            if (index != -1) {
                val newStatus = if (action == "accept") GuideRequestStatus.ACCEPTED else GuideRequestStatus.REJECTED
                val updated = activeRequests[index].copy(
                    status = newStatus,
                    rejectionRemarks = if (action == "reject") remarks else null
                )
                activeRequests[index] = updated
                return Result.success(updated)
            }
            return Result.failure(Exception("Request not found"))
        }

        override fun observeGuideRealtime(): Flow<String> = realtimeFlow.asSharedFlow()
    }
}
