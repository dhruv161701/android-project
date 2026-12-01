package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.NotificationCenterViewModel
import com.marwadiuniversity.projam.ui.NotificationTab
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
class NotificationCenterViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeNotificationRepository
    private lateinit var viewModel: NotificationCenterViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeNotificationRepository()
        viewModel = NotificationCenterViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadData_success_populatesNotificationsAndUnreadCount() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(3, state.notifications.size)
        assertEquals(2, state.unreadCount)
        assertEquals(1, state.announcements.size)
    }

    @Test
    fun testSelectTab_switchesBetweenNotificationsAndAnnouncements() = runTest {
        advanceUntilIdle()

        viewModel.selectTab(NotificationTab.ANNOUNCEMENTS)
        advanceUntilIdle()

        assertEquals(NotificationTab.ANNOUNCEMENTS, viewModel.uiState.value.selectedTab)

        viewModel.selectTab(NotificationTab.NOTIFICATIONS)
        advanceUntilIdle()

        assertEquals(NotificationTab.NOTIFICATIONS, viewModel.uiState.value.selectedTab)
    }

    @Test
    fun testSelectFilter_unread_filtersOnlyUnread() = runTest {
        advanceUntilIdle()

        viewModel.selectFilter("unread")
        advanceUntilIdle()

        val unreadList = viewModel.uiState.value.notifications
        assertEquals(2, unreadList.size)
        assertTrue(unreadList.all { !it.isRead })
    }

    @Test
    fun testSelectCategory_filtersByCategory() = runTest {
        advanceUntilIdle()

        viewModel.selectCategory("guide_update")
        advanceUntilIdle()

        val list = viewModel.uiState.value.notifications
        assertEquals(1, list.size)
        assertEquals("guide_update", list.first().category)
    }

    @Test
    fun testMarkNotificationAsRead_updatesStateAndUnreadCount() = runTest {
        advanceUntilIdle()

        viewModel.markNotificationAsRead("n_1")
        advanceUntilIdle()

        val item = viewModel.uiState.value.notifications.firstOrNull { it.id == "n_1" }
        assertNotNull(item)
        assertTrue(item!!.isRead)
        assertEquals(1, viewModel.uiState.value.unreadCount)
    }

    @Test
    fun testMarkAllAsRead_setsAllToReadAndZeroUnread() = runTest {
        advanceUntilIdle()

        viewModel.markAllAsRead()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(0, state.unreadCount)
        assertTrue(state.notifications.all { it.isRead })
        assertNotNull(state.actionSuccessMessage)
    }

    @Test
    fun testArchiveNotification_removesFromActiveList() = runTest {
        advanceUntilIdle()

        viewModel.archiveNotification("n_1")
        advanceUntilIdle()

        val list = viewModel.uiState.value.notifications
        assertEquals(2, list.size)
        assertTrue(list.none { it.id == "n_1" })
    }

    @Test
    fun testShowNotificationDetail_marksAsReadAndSetsDetail() = runTest {
        advanceUntilIdle()

        val unreadItem = viewModel.uiState.value.notifications.first { !it.isRead }
        viewModel.showNotificationDetail(unreadItem)
        advanceUntilIdle()

        val detail = viewModel.uiState.value.selectedNotificationDetail
        assertNotNull(detail)
        assertEquals(unreadItem.id, detail!!.id)

        viewModel.dismissDetails()
        assertNull(viewModel.uiState.value.selectedNotificationDetail)
    }

    @Test
    fun testShowAnnouncementDetail_marksAsReadAndSetsDetail() = runTest {
        advanceUntilIdle()

        val announcement = viewModel.uiState.value.announcements.first()
        viewModel.showAnnouncementDetail(announcement)
        advanceUntilIdle()

        val detail = viewModel.uiState.value.selectedAnnouncementDetail
        assertNotNull(detail)
        assertEquals(announcement.id, detail!!.id)
        assertTrue(detail.isRead)
    }

    @Test
    fun testErrorHandling_showsErrorMessage() = runTest {
        fakeRepo.shouldFail = true
        fakeRepo.failureMessage = "Network Disconnected"

        viewModel.loadData()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Network Disconnected", state.errorMessage)
    }
}
