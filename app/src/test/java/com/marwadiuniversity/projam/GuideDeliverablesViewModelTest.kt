package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.DeliverableSubmissionStatus
import com.marwadiuniversity.projam.ui.GuideDeliverablesViewModel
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
class GuideDeliverablesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeDeliverableRepository
    private lateinit var viewModel: GuideDeliverablesViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeDeliverableRepository()
        // Pre-populate a submission
        kotlinx.coroutines.runBlocking {
            fakeRepo.submitDeliverable(
                deliverableId = "deliv_1",
                teamId = "team_alpha",
                projectId = "proj_alpha",
                documentId = "doc_1",
                documentVersionId = "ver_1"
            )
        }
        viewModel = GuideDeliverablesViewModel(fakeRepo, "faculty_1")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadSubmissions_returnsGuidedTeamSubmissions() = runTest {
        viewModel.loadSubmissions()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(1, state.submissions.size)
        val sub = state.submissions.first()
        assertEquals("deliv_1", sub.deliverableId)
        assertEquals("submitted", sub.status)
        assertEquals(DeliverableSubmissionStatus.SUBMITTED, sub.statusEnum)
    }

    @Test
    fun testReviewSubmission_accept() = runTest {
        viewModel.loadSubmissions()
        advanceUntilIdle()

        val subId = viewModel.uiState.value.submissions.first().id
        viewModel.reviewSubmission(subId, "accept", "Excellent work, comprehensive SRS.")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        val updated = state.submissions.first()
        assertEquals("accepted", updated.status)
        assertEquals("Excellent work, comprehensive SRS.", updated.currentReviewFeedback)
        assertEquals("Dr. Rajesh Kumar", updated.reviewerName)
        assertEquals(DeliverableSubmissionStatus.ACCEPTED, updated.statusEnum)
        assertNotNull(state.actionSuccessMessage)
    }

    @Test
    fun testReviewSubmission_requestRevision() = runTest {
        viewModel.loadSubmissions()
        advanceUntilIdle()

        val subId = viewModel.uiState.value.submissions.first().id
        viewModel.reviewSubmission(subId, "request_revision", "Missing complete data dictionary and security model.")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val updated = state.submissions.first()
        assertEquals("revision_requested", updated.status)
        assertEquals(DeliverableSubmissionStatus.REVISION_REQUESTED, updated.statusEnum)
        assertEquals("Missing complete data dictionary and security model.", updated.currentReviewFeedback)
    }

    @Test
    fun testFilterSubmissions_byStatus() = runTest {
        viewModel.loadSubmissions()
        advanceUntilIdle()

        viewModel.setStatusFilter("accepted")
        assertEquals(0, viewModel.uiState.value.filteredSubmissions.size)

        viewModel.setStatusFilter("submitted")
        assertEquals(1, viewModel.uiState.value.filteredSubmissions.size)

        viewModel.setStatusFilter(null)
        assertEquals(1, viewModel.uiState.value.filteredSubmissions.size)
    }

    @Test
    fun testGetSignedUrl_returnsUrl() = runTest {
        val url = viewModel.getSignedUrl("team_alpha/srs_v1.pdf")
        assertNotNull(url)
        assertTrue(url?.contains("signed123") == true)
    }
}
