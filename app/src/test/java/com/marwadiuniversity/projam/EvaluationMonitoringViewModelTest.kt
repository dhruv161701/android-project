package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.EvaluationMonitoringUiState
import com.marwadiuniversity.projam.ui.EvaluationMonitoringViewModel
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
class EvaluationMonitoringViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeResultRepository
    private lateinit var viewModel: EvaluationMonitoringViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeResultRepository()
        viewModel = EvaluationMonitoringViewModel(fakeRepo, "round_3")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadMonitoring_success_populatesOverallAndTeamsAndReviewers() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Success state but got $state", state is EvaluationMonitoringUiState.Success)
        val success = state as EvaluationMonitoringUiState.Success

        assertEquals("round_3", success.monitoring.reviewRoundId)
        assertEquals(6, success.monitoring.overall.totalTeams)
        assertEquals(18, success.monitoring.overall.totalStudents)
        assertEquals(36, success.monitoring.overall.expectedEvaluations)
        assertEquals(36, success.monitoring.overall.submittedEvaluations)
        assertEquals(0, success.monitoring.overall.missingEvaluations)
        assertTrue(success.monitoring.overall.isReadyForFinalization)

        assertEquals(2, success.monitoring.teams.size)
        assertEquals("Alpha Developers", success.monitoring.teams[0].teamName)
        assertTrue(success.monitoring.teams[0].isComplete)

        assertEquals(2, success.monitoring.reviewers.size)
        assertEquals("Dr. Rajesh Patel", success.monitoring.reviewers[0].facultyName)
        assertTrue(success.monitoring.reviewers[0].isComplete)
    }

    @Test
    fun testTabSwitching_updatesSelectedTab() = runTest {
        advanceUntilIdle()

        viewModel.setTab(1)
        advanceUntilIdle()

        val success = viewModel.uiState.value as EvaluationMonitoringUiState.Success
        assertEquals(1, success.selectedTab)
    }

    @Test
    fun testFinalizeResults_showsSuccessMessage() = runTest {
        advanceUntilIdle()

        viewModel.finalizeResults("hod_01")
        advanceUntilIdle()

        val success = viewModel.uiState.value as EvaluationMonitoringUiState.Success
        assertNotNull(success.actionSuccessMessage)
    }
}
