package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.HodDeliverablesViewModel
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HodDeliverablesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeDeliverableRepository
    private lateinit var viewModel: HodDeliverablesViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeDeliverableRepository()
        viewModel = HodDeliverablesViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadDeliverables_returnsSeededDeliverables() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(1, state.deliverables.size)
        assertEquals("System Requirements Specification (SRS)", state.deliverables.first().title)
    }

    @Test
    fun testCreateDeliverable_success() = runTest {
        advanceUntilIdle()

        viewModel.saveDeliverable(
            id = null,
            title = "Final Project Report",
            description = "Complete capstone documentation",
            instructions = "Follow IEEE formatting guidelines",
            dueDate = "2026-12-01 23:59:00",
            requiredCategory = "project_report",
            allowedFormats = listOf("pdf", "docx"),
            maxFileSizeMb = 30,
            isRequired = true,
            allowLate = false,
            status = "published"
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        assertEquals(2, state.deliverables.size)
        assertEquals("Final Project Report", state.deliverables.first().title)
        assertNotNull(state.actionSuccessMessage)
    }

    @Test
    fun testArchiveAndPublishDeliverable() = runTest {
        advanceUntilIdle()

        val delivId = viewModel.uiState.value.deliverables.first().id
        viewModel.archiveDeliverable(delivId)
        advanceUntilIdle()

        val archived = viewModel.uiState.value.deliverables.find { it.id == delivId }
        assertEquals("archived", archived?.status)

        viewModel.publishDeliverable(delivId)
        advanceUntilIdle()

        val published = viewModel.uiState.value.deliverables.find { it.id == delivId }
        assertEquals("published", published?.status)
    }
}
