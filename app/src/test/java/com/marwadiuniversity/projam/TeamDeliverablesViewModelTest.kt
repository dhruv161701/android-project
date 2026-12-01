package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.DeliverableSubmissionStatus
import com.marwadiuniversity.projam.ui.TeamDeliverablesViewModel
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
class TeamDeliverablesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeDeliverableRepository
    private lateinit var viewModel: TeamDeliverablesViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeDeliverableRepository()
        viewModel = TeamDeliverablesViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadDeliverables_initiallyNotSubmitted() = runTest {
        viewModel.loadDeliverables("team_alpha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.isTeamLeader)
        assertEquals(1, state.deliverables.size)
        val deliv = state.deliverables.first()
        assertEquals("deliv_1", deliv.id)
        assertNull(deliv.submission)
        assertEquals(DeliverableSubmissionStatus.NOT_SUBMITTED, deliv.currentSubmissionStatus)
        assertEquals(1, state.availableDocuments.size)
    }

    @Test
    fun testSubmitDeliverable_fromExistingDocument_success() = runTest {
        viewModel.loadDeliverables("team_alpha")
        advanceUntilIdle()

        viewModel.submitDeliverable(
            deliverableId = "deliv_1",
            teamId = "team_alpha",
            projectId = "proj_alpha",
            documentId = "doc_1",
            documentVersionId = "ver_1"
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        val deliv = state.deliverables.first()
        assertNotNull(deliv.submission)
        assertEquals("submitted", deliv.submission?.status)
        assertEquals(DeliverableSubmissionStatus.SUBMITTED, deliv.currentSubmissionStatus)
        assertEquals("srs_v1.pdf", deliv.submission?.fileName)
        assertNotNull(state.actionSuccessMessage)
    }

    @Test
    fun testUploadAndSubmitDeliverable_success() = runTest {
        viewModel.loadDeliverables("team_alpha")
        advanceUntilIdle()

        viewModel.uploadAndSubmitDeliverable(
            deliverableId = "deliv_1",
            teamId = "team_alpha",
            projectId = "proj_alpha",
            title = "Final SRS Document",
            category = "srs",
            fileName = "final_srs.pdf",
            fileSizeBytes = 5 * 1024 * 1024,
            fileType = "pdf",
            fileBytes = byteArrayOf(10, 20, 30)
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        val deliv = state.deliverables.first()
        assertNotNull(deliv.submission)
        assertEquals("final_srs.pdf", deliv.submission?.fileName)
        assertEquals(DeliverableSubmissionStatus.SUBMITTED, deliv.currentSubmissionStatus)
    }
}
