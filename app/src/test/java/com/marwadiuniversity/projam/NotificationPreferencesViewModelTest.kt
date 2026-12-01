package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.NotificationPreferencesViewModel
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
class NotificationPreferencesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeNotificationRepository
    private lateinit var viewModel: NotificationPreferencesViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeNotificationRepository()
        viewModel = NotificationPreferencesViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadPreferences_success_populatesToggles() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.preferences.teamInvitations)
        assertTrue(state.preferences.chatMessages)
        assertTrue(state.preferences.guideUpdates)
        assertTrue(state.preferences.announcements)
    }

    @Test
    fun testUpdateToggle_disablesChatAndSaves() = runTest {
        advanceUntilIdle()

        viewModel.updateToggle(chatMessages = false)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.preferences.chatMessages)
        assertEquals("Preferences updated.", state.actionSuccessMessage)
        assertFalse(fakeRepo.preferences.chatMessages)
    }

    @Test
    fun testErrorHandling_showsErrorMessage() = runTest {
        fakeRepo.shouldFail = true
        fakeRepo.failureMessage = "Database lock error"

        viewModel.loadPreferences()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Database lock error", state.errorMessage)
    }
}
