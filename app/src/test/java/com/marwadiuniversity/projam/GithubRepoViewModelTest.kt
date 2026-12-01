package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.GithubRepoOption
import com.marwadiuniversity.projam.ui.GithubRepoViewModel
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
class GithubRepoViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeGithubRepository
    private lateinit var viewModel: GithubRepoViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeGithubRepository()
        viewModel = GithubRepoViewModel(fakeRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadRepository_initiallyNull_andIdentifiesLeader() = runTest {
        viewModel.loadRepository("team_alpha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.connectedRepo)
        assertTrue(state.isTeamLeader)
    }

    @Test
    fun testSearchRepositories_returnsAvailableOptions() = runTest {
        viewModel.searchRepositories("mobile")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isSearchingRepos)
        assertEquals(1, state.availableRepos.size)
        assertEquals("projam-mobile", state.availableRepos.first().name)
    }

    @Test
    fun testLinkRepository_viaOption_success() = runTest {
        val option = GithubRepoOption(
            id = 101L,
            name = "projam-mobile",
            fullName = "student-lead/projam-mobile",
            owner = "student-lead",
            htmlUrl = "https://github.com/student-lead/projam-mobile",
            description = "Android app",
            defaultBranch = "main",
            isPrivate = false
        )

        viewModel.linkRepository("team_alpha", "proj_alpha", option)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        assertNotNull(state.connectedRepo)
        assertEquals("projam-mobile", state.connectedRepo?.repoName)
        assertEquals("CONNECTED", state.connectedRepo?.status)
        assertNotNull(state.actionSuccessMessage)
    }

    @Test
    fun testLinkCustomRepository_success() = runTest {
        viewModel.linkCustomRepository(
            teamId = "team_alpha",
            projectId = "proj_alpha",
            owner = "custom-org",
            name = "custom-repo",
            url = "https://github.com/custom-org/custom-repo",
            branch = "develop",
            isPrivate = true
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        assertNotNull(state.connectedRepo)
        assertEquals("custom-org/custom-repo", state.connectedRepo?.repoFullName)
        assertEquals("develop", state.connectedRepo?.defaultBranch)
        assertTrue(state.connectedRepo?.isPrivate == true)
    }

    @Test
    fun testDisconnectRepository_success() = runTest {
        // Link first
        val option = fakeRepo.sampleRepoOptions.first()
        viewModel.linkRepository("team_alpha", "proj_alpha", option)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.connectedRepo)

        // Disconnect
        viewModel.disconnectRepository("team_alpha")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        assertNull(state.connectedRepo)
        assertEquals("Repository disconnected.", state.actionSuccessMessage)
    }

    @Test
    fun testFailureHandling_displaysError() = runTest {
        fakeRepo.shouldFail = true
        fakeRepo.failureMessage = "GitHub API rate limit exceeded"

        viewModel.linkCustomRepository(
            teamId = "team_alpha",
            projectId = "proj_alpha",
            owner = "org",
            name = "repo",
            url = "https://github.com/org/repo",
            branch = "main",
            isPrivate = false
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isActionLoading)
        assertNull(state.connectedRepo)
        assertEquals("GitHub API rate limit exceeded", state.errorMessage)
    }

    @Test
    fun testNonLeader_cannotLinkOrDisconnect_displaysAccessDenied() = runTest {
        fakeRepo.isLeaderOverride = false

        viewModel.loadRepository("team_alpha", knownIsLeader = false)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isTeamLeader)

        // Attempt link
        val option = fakeRepo.sampleRepoOptions.first()
        viewModel.linkRepository("team_alpha", "proj_alpha", option)
        advanceUntilIdle()

        assertEquals("Access denied: Only the team leader can connect a GitHub repository.", viewModel.uiState.value.errorMessage)

        // Attempt disconnect
        viewModel.disconnectRepository("team_alpha")
        advanceUntilIdle()

        assertEquals("Access denied: Only the team leader can disconnect the GitHub repository.", viewModel.uiState.value.errorMessage)
    }
}
