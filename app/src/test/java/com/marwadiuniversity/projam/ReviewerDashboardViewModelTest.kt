package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.ReviewerDashboardUiState
import com.marwadiuniversity.projam.ui.ReviewerDashboardViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewerDashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeEvaluationRepository
    private lateinit var viewModel: ReviewerDashboardViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeEvaluationRepository()
        viewModel = ReviewerDashboardViewModel(fakeRepo, "fac_reviewer_1")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadDashboard_success_populatesStatsAndSessions() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Success state but got $state", state is ReviewerDashboardUiState.Success)
        val success = state as ReviewerDashboardUiState.Success

        assertEquals(2, success.stats.totalAssignedSessions)
        assertEquals(1, success.stats.todaySessions)
        assertEquals(1, success.stats.upcomingSessions)
        assertEquals(2, success.sessions.size)
        assertEquals("Alpha Developers", success.sessions[0].teamName)
        assertEquals("Beta Coders", success.sessions[1].teamName)
    }

    @Test
    fun testFilterByStatus_pending_filtersCorrectly() = runTest {
        advanceUntilIdle()

        viewModel.filterByStatus("pending")
        advanceUntilIdle()

        val success = viewModel.uiState.value as ReviewerDashboardUiState.Success
        val filtered = success.filteredSessions

        // Only Alpha Developers is pending (1/3 submitted); Beta Coders has 2/2 submitted (completed)
        assertEquals(1, filtered.size)
        assertEquals("Alpha Developers", filtered[0].teamName)
        assertTrue(filtered[0].isPending)
    }

    @Test
    fun testFilterByStatus_completed_filtersCorrectly() = runTest {
        advanceUntilIdle()

        viewModel.filterByStatus("completed")
        advanceUntilIdle()

        val success = viewModel.uiState.value as ReviewerDashboardUiState.Success
        val filtered = success.filteredSessions

        assertEquals(1, filtered.size)
        assertEquals("Beta Coders", filtered[0].teamName)
        assertTrue(filtered[0].isEvaluated)
    }

    @Test
    fun testSearchSessions_byKeyword_filtersCorrectly() = runTest {
        advanceUntilIdle()

        viewModel.searchSessions("Disaster")
        advanceUntilIdle()

        val success = viewModel.uiState.value as ReviewerDashboardUiState.Success
        val filtered = success.filteredSessions

        assertEquals(1, filtered.size)
        assertEquals("Beta Coders", filtered[0].teamName)
        assertTrue(filtered[0].projectTitle?.contains("Disaster") == true)
    }

    @Test
    fun testLoadDashboard_failure_showsErrorState() = runTest {
        fakeRepo.shouldFail = true
        fakeRepo.failureMessage = "Network timeout"

        val failViewModel = ReviewerDashboardViewModel(fakeRepo, "fac_reviewer_1")
        advanceUntilIdle()

        val state = failViewModel.uiState.value
        assertTrue("Expected Error state but got $state", state is ReviewerDashboardUiState.Error)
        assertEquals("Network timeout", (state as ReviewerDashboardUiState.Error).message)
    }
}
