package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.ui.AcademicPeriodViewModel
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
class AcademicPeriodViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeHodRepository: FakeHodRepository
    private lateinit var viewModel: AcademicPeriodViewModel

    private val samplePeriod1 = AcademicPeriod(
        id = "period_1",
        name = "2025-26 Even Semester",
        code = "AY25-26-EVEN",
        startDate = "2026-01-05",
        endDate = "2026-06-30",
        isActive = true,
        teamsCount = 10,
        projectsCount = 10
    )

    private val samplePeriod2 = AcademicPeriod(
        id = "period_2",
        name = "2025-26 Odd Semester",
        code = "AY25-26-ODD",
        startDate = "2025-07-01",
        endDate = "2025-12-24",
        isActive = false,
        teamsCount = 8,
        projectsCount = 8
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeHodRepository = FakeHodRepository(
            initialPeriods = mutableListOf(samplePeriod1, samplePeriod2)
        )
        viewModel = AcademicPeriodViewModel(fakeHodRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialLoad_populatesPeriods() = runTest(testDispatcher) {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.periods.size)
        assertTrue("Period 1 should be active", state.periods.first { it.id == "period_1" }.isActive)
    }

    @Test
    fun testSaveAcademicPeriod_validationRejectsInvalidInputs() = runTest(testDispatcher) {
        advanceUntilIdle()

        // Empty name
        viewModel.saveAcademicPeriod(name = "", code = "AY26-27", startDate = "2026-07-01", endDate = "2026-12-31", isActive = false)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("name is required"))

        // End date before start date
        viewModel.saveAcademicPeriod(name = "2026-27 Odd", code = "AY26-27", startDate = "2026-12-31", endDate = "2026-07-01", isActive = false)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("on or after start date"))
    }

    @Test
    fun testCreateAcademicPeriod_addsSuccessfully() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.openCreateDialog()
        viewModel.saveAcademicPeriod(
            name = "2026-27 Odd Semester",
            code = "AY26-27-ODD",
            startDate = "2026-07-01",
            endDate = "2026-12-24",
            isActive = false
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Academic period created"))
        assertEquals(3, state.periods.size)
    }

    @Test
    fun testActivatePeriod_setsActiveAndDeactivatesOthers() = runTest(testDispatcher) {
        advanceUntilIdle()

        assertFalse(samplePeriod2.isActive)

        viewModel.activatePeriod(samplePeriod2)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("set as active"))

        val p2 = state.periods.first { it.id == "period_2" }
        val p1 = state.periods.first { it.id == "period_1" }

        assertTrue("Period 2 must now be active", p2.isActive)
        assertFalse("Period 1 must now be inactive", p1.isActive)
    }
}
