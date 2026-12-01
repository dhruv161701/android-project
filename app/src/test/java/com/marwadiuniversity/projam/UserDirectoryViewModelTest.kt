package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.UserDirectoryItem
import com.marwadiuniversity.projam.ui.UserDirectoryViewModel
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
class UserDirectoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeHodRepository: FakeHodRepository
    private lateinit var viewModel: UserDirectoryViewModel

    private val user1 = UserDirectoryItem("u1", "Aarav Sharma", "aarav@test.com", "student", "Computer Engineering", null, true, "CyberShield")
    private val user2 = UserDirectoryItem("u2", "Dr. Rajesh Varma", "rajesh@test.com", "guide_faculty", "Computer Engineering", null, true, null)
    private val user3 = UserDirectoryItem("u3", "Prof. Ramesh Joshi", "ramesh@test.com", "hod", "Computer Engineering", null, true, null)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeHodRepository = FakeHodRepository(
            initialUsers = mutableListOf(user1, user2, user3)
        )
        viewModel = UserDirectoryViewModel(fakeHodRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialLoad_populatesAllUsers() = runTest(testDispatcher) {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(3, state.users.size)
        assertEquals(3, state.filteredUsers.size)
    }

    @Test
    fun testSearchUsers_filtersByNameAndEmail() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.searchUsers("Aarav")
        advanceUntilIdle()

        val state1 = viewModel.uiState.value
        assertEquals(1, state1.filteredUsers.size)
        assertEquals("Aarav Sharma", state1.filteredUsers.first().name)

        viewModel.searchUsers("rajesh@test.com")
        advanceUntilIdle()

        val state2 = viewModel.uiState.value
        assertEquals(1, state2.filteredUsers.size)
        assertEquals("Dr. Rajesh Varma", state2.filteredUsers.first().name)
    }

    @Test
    fun testFilterByRole_filtersCorrectly() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.filterByRole("Students")
        advanceUntilIdle()

        val studentState = viewModel.uiState.value
        assertEquals(1, studentState.filteredUsers.size)
        assertEquals("student", studentState.filteredUsers.first().role)

        viewModel.filterByRole("Faculty")
        advanceUntilIdle()

        val facultyState = viewModel.uiState.value
        assertEquals(1, facultyState.filteredUsers.size)
        assertEquals("guide_faculty", facultyState.filteredUsers.first().role)

        viewModel.filterByRole("All")
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.filteredUsers.size)
    }
}
