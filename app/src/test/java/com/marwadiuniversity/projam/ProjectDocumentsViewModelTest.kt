package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.ProjectDocumentsViewModel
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
class ProjectDocumentsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeDeliverableRepository
    private lateinit var viewModel: ProjectDocumentsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeDeliverableRepository()
        viewModel = ProjectDocumentsViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadDocuments_success() = runTest {
        viewModel.loadDocuments("team_alpha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.isTeamLeader)
        assertEquals(1, state.documents.size)
        assertEquals("System Requirements Specification", state.documents.first().title)
        assertEquals(1, state.filteredDocuments.size)
    }

    @Test
    fun testCategoryFiltering() = runTest {
        viewModel.loadDocuments("team_alpha")
        advanceUntilIdle()

        viewModel.selectCategory("srs")
        assertEquals(1, viewModel.uiState.value.filteredDocuments.size)

        viewModel.selectCategory("presentation")
        assertEquals(0, viewModel.uiState.value.filteredDocuments.size)

        viewModel.selectCategory(null)
        assertEquals(1, viewModel.uiState.value.filteredDocuments.size)
    }

    @Test
    fun testSearchFiltering() = runTest {
        viewModel.loadDocuments("team_alpha")
        advanceUntilIdle()

        viewModel.searchDocuments("requirements")
        assertEquals(1, viewModel.uiState.value.filteredDocuments.size)

        viewModel.searchDocuments("nonexistent")
        assertEquals(0, viewModel.uiState.value.filteredDocuments.size)
    }

    @Test
    fun testUploadDocument_success() = runTest {
        viewModel.loadDocuments("team_alpha")
        advanceUntilIdle()

        viewModel.uploadDocument(
            teamId = "team_alpha",
            projectId = "proj_alpha",
            title = "Architecture Design Document",
            category = "system_design",
            description = "High level architecture",
            fileName = "architecture.pdf",
            fileSizeBytes = 2 * 1024 * 1024,
            fileType = "pdf",
            fileBytes = byteArrayOf(1, 2, 3)
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        assertEquals(2, state.documents.size)
        assertEquals("Architecture Design Document", state.documents.first().title)
        assertNotNull(state.actionSuccessMessage)
    }

    @Test
    fun testUploadNewVersion_success() = runTest {
        viewModel.loadDocuments("team_alpha")
        advanceUntilIdle()

        viewModel.selectDocument(viewModel.uiState.value.documents.first())

        viewModel.uploadNewVersion(
            documentId = "doc_1",
            fileName = "srs_v2.pdf",
            fileSizeBytes = 4 * 1024 * 1024,
            fileType = "pdf",
            changelog = "Added data flow diagrams",
            fileBytes = byteArrayOf(4, 5, 6)
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        val selected = state.selectedDocument
        assertNotNull(selected)
        assertEquals(2, selected?.currentVersionNumber)
        assertEquals("srs_v2.pdf", selected?.fileName)
        assertEquals(2, selected?.versions?.size)
    }

    @Test
    fun testDeleteDocument_success() = runTest {
        viewModel.loadDocuments("team_alpha")
        advanceUntilIdle()

        viewModel.deleteDocument("doc_1", "team_alpha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(0, state.documents.size)
        assertEquals(0, state.filteredDocuments.size)
    }

    @Test
    fun testGetSignedUrl_returnsValidUrl() = runTest {
        val url = viewModel.getSignedUrl("team_alpha/srs_v1.pdf")
        assertNotNull(url)
        assertTrue(url?.contains("signed123") == true)
    }
}
