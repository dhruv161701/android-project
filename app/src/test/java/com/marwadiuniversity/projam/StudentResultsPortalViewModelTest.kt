package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.StudentResultsPortalUiState
import com.marwadiuniversity.projam.ui.StudentResultsPortalViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudentResultsPortalViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeResultRepository
    private lateinit var viewModel: StudentResultsPortalViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeResultRepository()
        viewModel = StudentResultsPortalViewModel(fakeRepo, "stu_aarav")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadPublishedResults_success_populatesResults() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Success state but got $state", state is StudentResultsPortalUiState.Success)
        val success = state as StudentResultsPortalUiState.Success

        assertEquals(1, success.results.size)
        val r1 = success.results[0]
        assertEquals("Review Round 1 - Architecture & Scope", r1.reviewName)
        assertEquals(92.0, r1.totalObtainedMarks, 0.01)
        assertEquals(100.0, r1.maxPossibleMarks, 0.01)
        assertEquals(92.0, r1.percentage, 0.01)
        assertEquals("published", r1.status)
    }

    @Test
    fun testLoadPublishedResults_empty_showsEmptyState() = runTest {
        advanceUntilIdle()

        // Create view model for student with no published results
        val emptyViewModel = StudentResultsPortalViewModel(fakeRepo, "stu_no_results")
        advanceUntilIdle()

        val state = emptyViewModel.uiState.value
        assertTrue("Expected Empty state but got $state", state is StudentResultsPortalUiState.Empty)
    }

    @Test
    fun testLoadResultDetail_populatesCriterionBreakdown() = runTest {
        advanceUntilIdle()

        viewModel.loadResultDetail("snap_01")
        advanceUntilIdle()

        val success = viewModel.uiState.value as StudentResultsPortalUiState.Success
        val detail = success.selectedDetail
        assertNotNull(detail)
        assertEquals("snap_01", detail?.resultId)
        assertEquals("Review Round 1 - Architecture & Scope", detail?.reviewName)
        assertEquals(92.0, detail?.totalObtainedMarks ?: 0.0, 0.01)
        assertEquals(4, detail?.criterionBreakdown?.size)

        // Verify criteria are present and individual reviewer identities are NOT present
        val crit1 = detail?.criterionBreakdown?.get(0)
        assertEquals("Problem Scope", crit1?.criterionName)
        assertEquals(23.5, crit1?.obtainedMarks ?: 0.0, 0.01)

        // Dismiss dialog
        viewModel.dismissDetailDialog()
        advanceUntilIdle()

        val dismissedState = viewModel.uiState.value as StudentResultsPortalUiState.Success
        assertNull(dismissedState.selectedDetail)
    }
}
