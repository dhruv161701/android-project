package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.EvaluationStatus
import com.marwadiuniversity.projam.ui.ReviewSummaryUiState
import com.marwadiuniversity.projam.ui.ReviewSummaryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewSummaryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeEvaluationRepository
    private lateinit var viewModel: ReviewSummaryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeEvaluationRepository()
        viewModel = ReviewSummaryViewModel(
            repository = fakeRepo,
            scheduleId = "sched_1",
            currentFacultyId = "fac_reviewer_1"
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadSummary_success_calculatesMetricsCorrectly() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Success state but got $state", state is ReviewSummaryUiState.Success)
        val success = state as ReviewSummaryUiState.Success
        val summary = success.summary

        // Seed: 3 students (1 submitted: Alice, 1 draft: Bob, 1 not started: Charlie)
        assertEquals(3, summary.totalStudentsAssigned)
        assertEquals(1, summary.studentsSubmitted)
        assertEquals(1, summary.studentsDraft)
        assertEquals(1, summary.studentsAwaiting)
        assertEquals(33, summary.progressPercentage)

        assertEquals(3, summary.students.size)
        val alice = summary.students.first { it.studentName == "Alice Johnson" }
        assertEquals(EvaluationStatus.SUBMITTED, alice.evaluationStatus)
        assertEquals(85.0, alice.totalObtainedMarks ?: 0.0, 0.001)
        assertEquals(85.0, alice.percentage, 0.001)
    }

    @Test
    fun testLoadSummary_failure_showsErrorState() = runTest {
        fakeRepo.shouldFail = true
        fakeRepo.failureMessage = "Summary computation error"

        val failViewModel = ReviewSummaryViewModel(fakeRepo, "sched_1", "fac_reviewer_1")
        advanceUntilIdle()

        val state = failViewModel.uiState.value
        assertTrue("Expected Error state but got $state", state is ReviewSummaryUiState.Error)
        assertEquals("Summary computation error", (state as ReviewSummaryUiState.Error).message)
    }
}
