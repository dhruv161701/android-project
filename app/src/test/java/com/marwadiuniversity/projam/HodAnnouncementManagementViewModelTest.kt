package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.HodAnnouncementManagementViewModel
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
class HodAnnouncementManagementViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeNotificationRepository
    private lateinit var viewModel: HodAnnouncementManagementViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeNotificationRepository()
        viewModel = HodAnnouncementManagementViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadAnnouncements_success_loadsAll() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.announcements.size)
    }

    @Test
    fun testFilterByStatus_published_returnsOnlyPublished() = runTest {
        advanceUntilIdle()

        viewModel.setStatusFilter("published")
        advanceUntilIdle()

        val list = viewModel.uiState.value.announcements
        assertEquals(1, list.size)
        assertTrue(list.all { it.isPublished })
    }

    @Test
    fun testSearchQuery_matchesTitle() = runTest {
        advanceUntilIdle()

        viewModel.setSearchQuery("SRS")
        advanceUntilIdle()

        val list = viewModel.uiState.value.announcements
        assertEquals(1, list.size)
        assertTrue(list.first().title.contains("SRS"))
    }

    @Test
    fun testSaveAnnouncement_createsDraft() = runTest {
        advanceUntilIdle()

        viewModel.saveAnnouncement(
            id = null,
            title = "Holiday Notice",
            message = "University will remain closed on Friday.",
            category = "general",
            targetAudience = "all"
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Announcement saved successfully.", state.actionSuccessMessage)
        val notice = state.announcements.firstOrNull { it.title == "Holiday Notice" }
        assertNotNull(notice)
        assertTrue(notice!!.isDraft)
    }

    @Test
    fun testPublishAnnouncement_changesStatusToPublished() = runTest {
        advanceUntilIdle()

        // "ann_2" is initially a draft
        viewModel.publishAnnouncement("ann_2")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Announcement published to recipients.", state.actionSuccessMessage)
        val ann2 = state.announcements.firstOrNull { it.id == "ann_2" }
        assertNotNull(ann2)
        assertTrue(ann2!!.isPublished)
    }

    @Test
    fun testArchiveAnnouncement_changesStatusToArchived() = runTest {
        advanceUntilIdle()

        viewModel.archiveAnnouncement("ann_1")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Announcement archived.", state.actionSuccessMessage)
        val ann1 = state.announcements.firstOrNull { it.id == "ann_1" }
        assertNotNull(ann1)
        assertTrue(ann1!!.isArchived)
    }

    @Test
    fun testValidation_emptyTitleOrMessage_setsError() = runTest {
        advanceUntilIdle()

        viewModel.saveAnnouncement(
            id = null,
            title = "",
            message = "Some message",
            category = "general",
            targetAudience = "all"
        )
        advanceUntilIdle()

        assertEquals("Title is required.", viewModel.uiState.value.errorMessage)
    }
}
