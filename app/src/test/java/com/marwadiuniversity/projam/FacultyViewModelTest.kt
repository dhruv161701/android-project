package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.GuideRepository
import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.GuideRequestStatus
import com.marwadiuniversity.projam.model.TeamGuideStatus
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.FacultyViewModel
import com.marwadiuniversity.projam.ui.GuideRequestTab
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
class FacultyViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeGuideRepository: FakeGuideRepository
    private lateinit var viewModel: FacultyViewModel

    private val facultyUser = UserProfile(
        id = "fac_1",
        name = "Dr. Rajesh Varma",
        email = "rajesh.varma@marwadieducation.edu.in",
        avatarUrl = null,
        role = UserRole.GUIDE_FACULTY,
        isProfileConfirmed = true
    )

    private val requestPending = GuideRequest(
        id = "req_1",
        teamId = "team_1",
        teamName = "CyberShield",
        projectTitle = "Malware Analysis",
        projectDescription = "Real-time network security analyzer",
        leaderId = "leader_1",
        leaderName = "Aarav Sharma",
        membersCount = 3,
        facultyId = "fac_1",
        facultyName = "Dr. Rajesh Varma",
        facultyDepartment = "Computer Engineering",
        status = GuideRequestStatus.PENDING,
        message = "We would be honored to have your mentorship."
    )

    private val requestAccepted = GuideRequest(
        id = "req_2",
        teamId = "team_2",
        teamName = "IoT Sparks",
        projectTitle = "Smart Metering",
        projectDescription = "LoRaWAN campus grid",
        leaderId = "leader_2",
        leaderName = "Priya Patel",
        membersCount = 2,
        facultyId = "fac_1",
        facultyName = "Dr. Rajesh Varma",
        facultyDepartment = "Computer Engineering",
        status = GuideRequestStatus.ACCEPTED
    )

    private val requestRejected = GuideRequest(
        id = "req_3",
        teamId = "team_3",
        teamName = "VisionAI",
        projectTitle = "Object Detection",
        projectDescription = "Edge TPU object detection",
        leaderId = "leader_3",
        leaderName = "Rohan Mehta",
        membersCount = 4,
        facultyId = "fac_1",
        facultyName = "Dr. Rajesh Varma",
        facultyDepartment = "Computer Engineering",
        status = GuideRequestStatus.REJECTED,
        rejectionRemarks = "Project domain outside my specialization"
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeAuthRepository = FakeAuthRepository().apply {
            currentUser = facultyUser
            activeRole = UserRole.GUIDE_FACULTY
            isConfirmed = true
        }
        fakeGuideRepository = FakeGuideRepository().apply {
            activeRequests.addAll(listOf(requestPending, requestAccepted, requestRejected))
        }
        viewModel = FacultyViewModel(fakeAuthRepository, fakeGuideRepository)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialRequestsLoadAndCounts() = runTest(testDispatcher) {
        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(3, state.allRequests.size)
        assertEquals(1, state.pendingCount)
        assertEquals(1, state.acceptedCount)
        assertEquals(1, state.rejectedCount)
        assertEquals(GuideRequestTab.PENDING, state.selectedTab)
        assertEquals(1, state.displayedRequests.size)
        assertEquals("CyberShield", state.displayedRequests.first().teamName)
    }

    @Test
    fun testTabSwitching() = runTest(testDispatcher) {
        viewModel.selectTab(GuideRequestTab.ACCEPTED)
        var state = viewModel.uiState.value
        assertEquals(GuideRequestTab.ACCEPTED, state.selectedTab)
        assertEquals(1, state.displayedRequests.size)
        assertEquals("IoT Sparks", state.displayedRequests.first().teamName)

        viewModel.selectTab(GuideRequestTab.REJECTED)
        state = viewModel.uiState.value
        assertEquals(GuideRequestTab.REJECTED, state.selectedTab)
        assertEquals(1, state.displayedRequests.size)
        assertEquals("VisionAI", state.displayedRequests.first().teamName)
    }

    @Test
    fun testAcceptRequest() = runTest(testDispatcher) {
        viewModel.acceptRequest(requestPending)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isProcessingAction)
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Accepted"))
        assertEquals(0, state.pendingCount)
        assertEquals(2, state.acceptedCount)
    }

    @Test
    fun testRejectRequestWithRemarks() = runTest(testDispatcher) {
        viewModel.rejectRequest(requestPending, "Domain misalignment with current semester bandwidth")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isProcessingAction)
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("rejected", ignoreCase = true))
        assertEquals(0, state.pendingCount)
        assertEquals(2, state.rejectedCount)

        val rejected = state.allRequests.first { it.id == requestPending.id }
        assertEquals(GuideRequestStatus.REJECTED, rejected.status)
        assertEquals("Domain misalignment with current semester bandwidth", rejected.rejectionRemarks)
    }

    @Test
    fun testSelectRequestForDetails() = runTest(testDispatcher) {
        viewModel.selectRequestForDetails(requestPending)
        assertEquals(requestPending.id, viewModel.uiState.value.selectedRequestForDetails?.id)

        viewModel.selectRequestForDetails(null)
        assertNull(viewModel.uiState.value.selectedRequestForDetails)
    }

    private class FakeGuideRepository : GuideRepository {
        val activeRequests = mutableListOf<GuideRequest>()
        private val realtimeFlow = MutableSharedFlow<String>()

        override suspend fun getEligibleFaculty(department: String?, query: String?): Result<List<FacultyMember>> {
            return Result.success(emptyList())
        }

        override suspend fun getTeamGuideStatus(teamId: String): Result<TeamGuideStatus> {
            return Result.success(TeamGuideStatus(teamId))
        }

        override suspend fun sendGuideRequest(teamId: String, facultyId: String, message: String?): Result<GuideRequest> {
            return Result.failure(Exception("Not implemented"))
        }

        override suspend fun cancelGuideRequest(requestId: String): Result<Unit> {
            return Result.success(Unit)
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
