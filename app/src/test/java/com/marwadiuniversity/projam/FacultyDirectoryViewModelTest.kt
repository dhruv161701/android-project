package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import com.marwadiuniversity.projam.ui.FacultyDirectoryViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FacultyDirectoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeHodRepository: FakeHodRepository
    private lateinit var viewModel: FacultyDirectoryViewModel

    private val sampleFaculty1 = HodFacultyGuideDistribution(
        facultyId = "fac_1",
        facultyName = "Dr. Rajesh Varma",
        department = "Computer Engineering",
        designation = "Associate Professor",
        assignedTeamsCount = 2,
        maxTeamsCapacity = 3,
        availableCapacity = 1,
        isAtCapacity = false,
        isOverCapacity = false,
        isEligible = true
    )

    private val sampleFaculty2 = HodFacultyGuideDistribution(
        facultyId = "fac_2",
        facultyName = "Dr. Ananya Iyer",
        department = "Information Technology",
        designation = "Professor",
        assignedTeamsCount = 3,
        maxTeamsCapacity = 3,
        availableCapacity = 0,
        isAtCapacity = true,
        isOverCapacity = false,
        isEligible = true
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeHodRepository = FakeHodRepository(
            initialFaculty = mutableListOf(sampleFaculty1, sampleFaculty2)
        )
        viewModel = FacultyDirectoryViewModel(fakeHodRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialLoad_populatesFacultyList() = runTest(testDispatcher) {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.facultyList.size)
        assertEquals(2, state.filteredFaculty.size)
        assertEquals("Dr. Rajesh Varma", state.facultyList.first().facultyName)
    }

    @Test
    fun testSearchFaculty_filtersByName() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.searchFaculty("Ananya")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.filteredFaculty.size)
        assertEquals("Dr. Ananya Iyer", state.filteredFaculty.first().facultyName)
    }

    @Test
    fun testFilterByDepartment_filtersCorrectly() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.filterByDepartment("Computer Engineering")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.filteredFaculty.size)
        assertEquals("Computer Engineering", state.filteredFaculty.first().department)

        viewModel.filterByDepartment("All")
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.filteredFaculty.size)
    }

    @Test
    fun testUpdateGuideCapacity_enforcesOverCapacityWarningAndSaves() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.openCapacityDialog(sampleFaculty1)
        // Capacity lowered to 1 while assigned count is 2 -> over capacity!
        viewModel.updateGuideCapacity(
            maxTeams = 1,
            isEligible = true,
            designation = "Associate Professor",
            department = "Computer Engineering"
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("over the new limit"))

        val updated = state.facultyList.first { it.facultyId == "fac_1" }
        assertEquals(1, updated.maxTeamsCapacity)
        assertEquals(2, updated.assignedTeamsCount)
        assertTrue("Must be marked over capacity", updated.isOverCapacity)
    }

    @Test
    fun testUpdateGuideCapacity_validationRejectsZeroOrNegative() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.openCapacityDialog(sampleFaculty1)
        viewModel.updateGuideCapacity(
            maxTeams = 0,
            isEligible = true,
            designation = null,
            department = null
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("at least 1"))
    }
}
