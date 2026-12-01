package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.ui.DepartmentManagementViewModel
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
class DepartmentManagementViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeHodRepository: FakeHodRepository
    private lateinit var viewModel: DepartmentManagementViewModel

    private val sampleDept1 = Department(
        id = "dept_1",
        code = "CE",
        name = "Computer Engineering",
        description = "Dept of Computer Engineering",
        isActive = true,
        studentCount = 42,
        facultyCount = 12
    )

    private val sampleDept2 = Department(
        id = "dept_2",
        code = "IT",
        name = "Information Technology",
        description = "Dept of Information Technology",
        isActive = false,
        studentCount = 28,
        facultyCount = 8
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeHodRepository = FakeHodRepository(
            initialDepartments = mutableListOf(sampleDept1, sampleDept2)
        )
        viewModel = DepartmentManagementViewModel(fakeHodRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialLoad_populatesDepartments() = runTest(testDispatcher) {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.departments.size)
        assertEquals(2, state.filteredDepartments.size)
        assertEquals("CE", state.departments.first().code)
    }

    @Test
    fun testSearchDepartments_filtersByCodeAndName() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.searchDepartments("Computer")
        advanceUntilIdle()

        val state1 = viewModel.uiState.value
        assertEquals(1, state1.filteredDepartments.size)
        assertEquals("CE", state1.filteredDepartments.first().code)

        viewModel.searchDepartments("IT")
        advanceUntilIdle()

        val state2 = viewModel.uiState.value
        assertEquals(1, state2.filteredDepartments.size)
        assertEquals("IT", state2.filteredDepartments.first().code)

        viewModel.searchDepartments("NonExistent")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.filteredDepartments.isEmpty())
    }

    @Test
    fun testSaveDepartment_validationRejectsEmptyFields() = runTest(testDispatcher) {
        advanceUntilIdle()

        // Empty code
        viewModel.saveDepartment(code = "", name = "Civil Engineering", description = null, isActive = true)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("code is required"))

        // Empty name
        viewModel.saveDepartment(code = "CV", name = "   ", description = null, isActive = true)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("name is required"))
    }

    @Test
    fun testCreateDepartment_addsNewDepartmentSuccessfully() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.openCreateDialog()
        viewModel.saveDepartment(
            code = "AI",
            name = "Artificial Intelligence",
            description = "AI and Data Science",
            isActive = true
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Department created"))
        assertEquals(3, state.departments.size)
        assertEquals("AI", state.departments.first().code)
    }

    @Test
    fun testEditDepartment_updatesExistingDepartment() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.openEditDialog(sampleDept1)
        viewModel.saveDepartment(
            code = "CE",
            name = "Computer Science & Engineering",
            description = "Updated description",
            isActive = true
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("Department updated"))

        val updated = state.departments.first { it.id == "dept_1" }
        assertEquals("Computer Science & Engineering", updated.name)
        assertEquals("Updated description", updated.description)
    }

    @Test
    fun testToggleDepartmentActive_invertsActiveStatus() = runTest(testDispatcher) {
        advanceUntilIdle()

        assertTrue(sampleDept1.isActive)

        viewModel.toggleDepartmentActive(sampleDept1)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.actionSuccessMessage)
        assertTrue(state.actionSuccessMessage!!.contains("deactivated"))

        val updated = state.departments.first { it.id == "dept_1" }
        assertFalse(updated.isActive)
    }
}
