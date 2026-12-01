package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.ui.RepositoryActivityTab
import com.marwadiuniversity.projam.ui.RepositoryActivityViewModel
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
class RepositoryActivityViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeGithubRepository
    private lateinit var viewModel: RepositoryActivityViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeGithubRepository()
        viewModel = RepositoryActivityViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadActivity_loadsRepositoryAndActivityData() = runTest {
        // First link a repository in fake
        fakeRepo.linkRepository(
            teamId = "team_alpha",
            projectId = "proj_alpha",
            repoOwner = "student-lead",
            repoName = "projam-mobile",
            repoUrl = "https://github.com/student-lead/projam-mobile",
            description = "Mobile repo",
            defaultBranch = "main",
            isPrivate = false
        )

        viewModel.loadActivity("team_alpha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.repository)
        assertEquals("student-lead/projam-mobile", state.repository?.repoFullName)
        assertEquals(2, state.activity.commits.size)
        assertEquals(1, state.activity.pullRequests.size)
        assertEquals(2, state.activity.branches.size)
    }

    @Test
    fun testSelectTab_updatesActiveTab() = runTest {
        assertEquals(RepositoryActivityTab.COMMITS, viewModel.uiState.value.selectedTab)

        viewModel.selectTab(RepositoryActivityTab.PULL_REQUESTS)
        assertEquals(RepositoryActivityTab.PULL_REQUESTS, viewModel.uiState.value.selectedTab)

        viewModel.selectTab(RepositoryActivityTab.BRANCHES)
        assertEquals(RepositoryActivityTab.BRANCHES, viewModel.uiState.value.selectedTab)
    }

    @Test
    fun testForceRefresh_updatesActivityAndShowsMessage() = runTest {
        fakeRepo.linkRepository(
            teamId = "team_alpha",
            projectId = "proj_alpha",
            repoOwner = "student-lead",
            repoName = "projam-mobile",
            repoUrl = "https://github.com/student-lead/projam-mobile"
        )

        viewModel.loadActivity("team_alpha", forceRefresh = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isRefreshing)
        assertEquals("Repository activity refreshed.", state.actionSuccessMessage)
    }

    @Test
    fun testFailureHandling_displaysErrorMessage() = runTest {
        fakeRepo.shouldFail = true
        fakeRepo.failureMessage = "Repository not reachable"

        viewModel.loadActivity("team_alpha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals("Repository not reachable", state.errorMessage)
    }
}
