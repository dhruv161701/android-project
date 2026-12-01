package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.FacultyDashboardOverview
import com.marwadiuniversity.projam.model.MeetingRecord
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.MeetingRecordsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class MeetingRecordsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeFacultyRepository: FakeFacultyRepository
    private lateinit var viewModel: MeetingRecordsViewModel

    private val facultyUser = UserProfile(
        id = "fac_1",
        name = "Dr. Rajesh Varma",
        email = "rajesh.varma@marwadieducation.edu.in",
        avatarUrl = null,
        role = UserRole.GUIDE_FACULTY,
        isProfileConfirmed = true
    )

    private val studentUser = UserProfile(
        id = "student_1",
        name = "Aarav Sharma",
        email = "aarav.sharma@marwadieducation.edu.in",
        avatarUrl = null,
        role = UserRole.STUDENT,
        isProfileConfirmed = true
    )

    private val existingRecord = MeetingRecord(
        id = "rec_1",
        teamId = "team_1",
        projectId = "proj_1",
        facultyId = "fac_1",
        facultyName = "Dr. Rajesh Varma",
        meetingDate = "2026-03-05T14:30:00Z",
        notes = "Sprint 1 review. Completed dataset collection. Moving to preprocessing.",
        createdAt = "2026-03-05T14:30:00Z",
        updatedAt = "2026-03-05T14:30:00Z"
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeAuthRepository = FakeAuthRepository()
        fakeAuthRepository.currentUser = facultyUser
        fakeFacultyRepository = FakeFacultyRepository(
            initialOverview = FacultyDashboardOverview(0, 0, 0, 0, emptyList(), emptyList()),
            initialRecords = mutableListOf(existingRecord)
        )
        viewModel = MeetingRecordsViewModel(fakeAuthRepository, fakeFacultyRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitAsFaculty_loadsRecordsAndGrantsFacultyPrivileges() = runTest(testDispatcher) {
        viewModel.init(teamId = "team_1", teamName = "HealthAI", projectTitle = "AI Diagnostics")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue("Faculty guide should have editing privileges", state.isFacultyGuide)
        assertEquals("team_1", state.teamId)
        assertEquals("HealthAI", state.teamName)
        assertEquals(1, state.meetingRecords.size)
        assertEquals("rec_1", state.meetingRecords.first().id)
    }

    @Test
    fun testInitAsStudent_loadsRecordsInReadOnlyMode() = runTest(testDispatcher) {
        fakeAuthRepository.currentUser = studentUser
        val studentVm = MeetingRecordsViewModel(fakeAuthRepository, fakeFacultyRepository)

        studentVm.init(teamId = "team_1", teamName = "HealthAI", projectTitle = "AI Diagnostics")
        advanceUntilIdle()

        val state = studentVm.uiState.value
        assertFalse(state.isLoading)
        assertFalse("Student must NOT have faculty editing privileges", state.isFacultyGuide)
        assertEquals(1, state.meetingRecords.size)

        // Attempting to create meeting as student should fail immediately
        studentVm.createMeetingRecord("2026-03-06T10:00:00Z", "Attempting student log")
        advanceUntilIdle()

        assertNotNull("Should report error when student tries to create record", studentVm.uiState.value.errorMessage)
        assertTrue(studentVm.uiState.value.errorMessage!!.contains("assigned faculty guide"))
    }

    @Test
    fun testCreateMeetingRecord_addsRecordAndNotifiesSuccess() = runTest(testDispatcher) {
        viewModel.init(teamId = "team_1")
        advanceUntilIdle()

        viewModel.createMeetingRecord(
            meetingDateIso = "2026-03-06T11:00:00Z",
            notes = "Discussed architecture for neural net model."
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isSubmitting)
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Meeting record added"))
        assertEquals(2, state.meetingRecords.size)

        // Clear action success
        viewModel.clearMessages()
        assertNull(viewModel.uiState.value.actionSuccessMessage)
    }

    @Test
    fun testCreateMeetingRecord_validationRejectsEmptyNotes() = runTest(testDispatcher) {
        viewModel.init(teamId = "team_1")
        advanceUntilIdle()

        viewModel.createMeetingRecord(meetingDateIso = "2026-03-06T11:00:00Z", notes = "   ")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isSubmitting)
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("Meeting notes cannot be empty"))
    }

    @Test
    fun testUpdateMeetingRecord_modifiesExistingRecord() = runTest(testDispatcher) {
        viewModel.init(teamId = "team_1")
        advanceUntilIdle()

        viewModel.updateMeetingRecord(
            recordId = "rec_1",
            meetingDateIso = "2026-03-05T16:00:00Z",
            notes = "Updated notes: Added evaluation criteria."
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Meeting record updated"))

        val updated = state.meetingRecords.first { it.id == "rec_1" }
        assertEquals("Updated notes: Added evaluation criteria.", updated.notes)
        assertEquals("2026-03-05T16:00:00Z", updated.meetingDate)
    }

    @Test
    fun testDeleteMeetingRecord_removesRecord() = runTest(testDispatcher) {
        viewModel.init(teamId = "team_1")
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.meetingRecords.size)

        viewModel.deleteMeetingRecord("rec_1")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Meeting record deleted"))
        assertEquals(0, state.meetingRecords.size)
    }
}
