package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.ResultStatus
import com.marwadiuniversity.projam.ui.HodResultDashboardUiState
import com.marwadiuniversity.projam.ui.HodResultDashboardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HodResultDashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeResultRepository
    private lateinit var viewModel: HodResultDashboardViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeResultRepository()
        viewModel = HodResultDashboardViewModel(fakeRepo, "dept_ict")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadData_success_populatesStatsAndRounds() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Success state but got $state", state is HodResultDashboardUiState.Success)
        val success = state as HodResultDashboardUiState.Success

        assertEquals(4, success.stats.totalReviewRounds)
        assertEquals(1, success.stats.awaitingEvaluation)
        assertEquals(1, success.stats.readyForVerification)
        assertEquals(1, success.stats.awaitingPublication)
        assertEquals(1, success.stats.publishedReviews)
        assertEquals(4, success.rounds.size)
    }

    @Test
    fun testFilterRounds_byStatus_filtersCorrectly() = runTest {
        advanceUntilIdle()

        // Filter: Ready for Verification
        viewModel.setFilter(ResultStatus.READY_FOR_VERIFICATION.technicalName)
        advanceUntilIdle()

        val success = viewModel.uiState.value as HodResultDashboardUiState.Success
        val filtered = success.filteredRounds
        assertEquals(1, filtered.size)
        assertEquals("round_3", filtered[0].id)
        assertEquals("Review Round 3 - Final Viva", filtered[0].name)

        // Filter: Published
        viewModel.setFilter(ResultStatus.PUBLISHED.technicalName)
        advanceUntilIdle()

        val publishedFiltered = (viewModel.uiState.value as HodResultDashboardUiState.Success).filteredRounds
        assertEquals(1, publishedFiltered.size)
        assertEquals("round_1", publishedFiltered[0].id)
    }

    @Test
    fun testSearchQuery_filtersRoundsByName() = runTest {
        advanceUntilIdle()

        viewModel.setSearchQuery("Final Viva")
        advanceUntilIdle()

        val success = viewModel.uiState.value as HodResultDashboardUiState.Success
        val filtered = success.filteredRounds
        assertEquals(1, filtered.size)
        assertEquals("round_3", filtered[0].id)
    }

    @Test
    fun testFinalizeResults_updatesStatusToFinalized() = runTest {
        advanceUntilIdle()

        viewModel.finalizeResults("round_3", "hod_01")
        advanceUntilIdle()

        val success = viewModel.uiState.value as HodResultDashboardUiState.Success
        assertNotNull(success.actionSuccessMessage)
        val finalizedRound = success.rounds.find { it.id == "round_3" }
        assertNotNull(finalizedRound)
        assertEquals(ResultStatus.FINALIZED.technicalName, finalizedRound?.resultStatus)
    }

    @Test
    fun testPublishResults_updatesStatusToPublished() = runTest {
        advanceUntilIdle()

        viewModel.publishResults("round_2", "hod_01")
        advanceUntilIdle()

        val success = viewModel.uiState.value as HodResultDashboardUiState.Success
        assertNotNull(success.actionSuccessMessage)
        val publishedRound = success.rounds.find { it.id == "round_2" }
        assertNotNull(publishedRound)
        assertEquals(ResultStatus.PUBLISHED.technicalName, publishedRound?.resultStatus)
    }
}
