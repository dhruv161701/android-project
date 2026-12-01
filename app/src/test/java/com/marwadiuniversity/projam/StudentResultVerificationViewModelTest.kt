package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.StudentResultVerificationUiState
import com.marwadiuniversity.projam.ui.StudentResultVerificationViewModel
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
class StudentResultVerificationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeResultRepository
    private lateinit var viewModel: StudentResultVerificationViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeResultRepository()
        viewModel = StudentResultVerificationViewModel(fakeRepo, "round_3", "Review Round 3 - Final Viva")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadStudents_populatesVerificationList() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Success state but got $state", state is StudentResultVerificationUiState.Success)
        val success = state as StudentResultVerificationUiState.Success

        assertEquals(2, success.students.size)
        assertEquals("Aarav Sharma", success.students[0].studentName)
        assertEquals(90.0, success.students[0].calculatedAverageScore ?: 0.0, 0.01)
        assertFalse(success.students[0].hasScoreDiscrepancy)

        assertEquals("Diya Mehta", success.students[1].studentName)
        assertEquals(72.5, success.students[1].calculatedAverageScore ?: 0.0, 0.01)
        assertTrue(success.students[1].hasScoreDiscrepancy)
    }

    @Test
    fun testFilterDiscrepanciesOnly_filtersCorrectly() = runTest {
        advanceUntilIdle()

        viewModel.toggleDiscrepanciesOnly(true)
        advanceUntilIdle()

        val success = viewModel.uiState.value as StudentResultVerificationUiState.Success
        val filtered = success.filteredStudents
        assertEquals(1, filtered.size)
        assertEquals("Diya Mehta", filtered[0].studentName)
        assertTrue(filtered[0].hasScoreDiscrepancy)
    }

    @Test
    fun testLoadStudentDetail_populatesSelectedStudentDetail() = runTest {
        advanceUntilIdle()

        viewModel.loadStudentDetail("stu_aarav")
        advanceUntilIdle()

        val success = viewModel.uiState.value as StudentResultVerificationUiState.Success
        val detail = success.selectedStudentDetail
        assertNotNull(detail)
        assertEquals("Aarav Sharma", detail?.studentName)
        assertEquals(4, detail?.criteriaAverages?.size)
        assertEquals(2, detail?.reviewerEvaluations?.size)

        // Verify reviewer evaluations are loaded with comments and criterion marks
        val rev1 = detail?.reviewerEvaluations?.get(0)
        assertEquals("Dr. Rajesh Patel", rev1?.reviewerName)
        assertEquals(92.0, rev1?.totalObtainedMarks ?: 0.0, 0.01)
        assertEquals(4, rev1?.marks?.size)

        // Dismiss detail dialog
        viewModel.dismissDetailDialog()
        advanceUntilIdle()

        val dismissedState = viewModel.uiState.value as StudentResultVerificationUiState.Success
        assertNull(dismissedState.selectedStudentDetail)
    }

    @Test
    fun testFinalizeResults_triggersRepositoryAndShowsSuccessMessage() = runTest {
        advanceUntilIdle()

        viewModel.finalizeResults("hod_01")
        advanceUntilIdle()

        val success = viewModel.uiState.value as StudentResultVerificationUiState.Success
        assertNotNull(success.actionSuccessMessage)
    }
}
