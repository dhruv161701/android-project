package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.EligibleReviewTeam
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.PanelFacultyMember
import com.marwadiuniversity.projam.model.ReviewPanel
import com.marwadiuniversity.projam.ui.ReviewDetailsViewModel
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
class ReviewDetailsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeReviewRepo: FakeReviewRepository
    private lateinit var fakeHodRepo: FakeHodRepository
    private lateinit var viewModel: ReviewDetailsViewModel

    private val testRoundId = "r_2" // Draft round in FakeReviewRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeReviewRepo = FakeReviewRepository()
        fakeHodRepo = FakeHodRepository()

        // Setup test data for round r_2
        fakeReviewRepo.eligibleTeams.addAll(
            listOf(
                EligibleReviewTeam(
                    teamId = "t_alpha",
                    teamName = "Alpha Team",
                    projectTitle = "AI Healthcare System",
                    leaderName = "Dhruv Student",
                    guideId = "fac_1_guide",
                    guideName = "Dr. Rajesh Kumar",
                    isAssignedToReview = false
                ),
                EligibleReviewTeam(
                    teamId = "t_beta",
                    teamName = "Beta Team",
                    projectTitle = "IoT Smart Campus",
                    leaderName = "Priya Sharma",
                    guideId = "fac_2_guide",
                    guideName = "Prof. Sneha Patel",
                    isAssignedToReview = false
                )
            )
        )

        val panelA = ReviewPanel(
            id = "p_1",
            reviewRoundId = testRoundId,
            name = "Panel A",
            facultyMembers = listOf(
                PanelFacultyMember(
                    id = "pf_1",
                    facultyId = "fac_1_guide",
                    facultyName = "Dr. Rajesh Kumar",
                    facultyEmail = "rajesh.kumar@marwadieducation.edu.in",
                    role = "chair"
                )
            )
        )
        fakeReviewRepo.panels.add(panelA)

        val panelB = ReviewPanel(
            id = "p_2",
            reviewRoundId = testRoundId,
            name = "Panel B",
            facultyMembers = listOf(
                PanelFacultyMember(
                    id = "pf_2",
                    facultyId = "fac_2_guide",
                    facultyName = "Prof. Sneha Patel",
                    facultyEmail = "sneha.patel@marwadieducation.edu.in",
                    role = "chair"
                )
            )
        )
        fakeReviewRepo.panels.add(panelB)

        viewModel = ReviewDetailsViewModel(testRoundId, fakeReviewRepo, fakeHodRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testReviewDetails_loadsRoundCriteriaTeamsPanels() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.reviewRound)
        assertEquals(testRoundId, state.reviewRound!!.id)
        assertEquals("Mid-Semester Progress Review", state.reviewRound!!.name)
        assertTrue(state.isDraft)
        assertEquals(2, state.panels.size)
        assertEquals(2, state.eligibleTeams.size)
    }

    @Test
    fun testReviewDetails_addAndEditCriterion_calculatesTotalMarks() = runTest {
        advanceUntilIdle()

        var addSuccess = false
        viewModel.addOrEditCriterion(
            id = null,
            name = "System Architecture",
            description = "Evaluation of modular design",
            maxMarks = 20.0,
            displayOrder = 1,
            onSuccess = { addSuccess = true }
        )
        advanceUntilIdle()

        assertTrue(addSuccess)
        assertEquals(1, viewModel.uiState.value.criteria.size)
        assertEquals(20.0, viewModel.uiState.value.totalMaxMarks, 0.01)

        // Add second criterion
        viewModel.addOrEditCriterion(
            id = null,
            name = "Code Quality & Testing",
            description = "Coverage and formatting",
            maxMarks = 15.0,
            displayOrder = 2,
            onSuccess = { addSuccess = true }
        )
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.criteria.size)
        assertEquals(35.0, viewModel.uiState.value.totalMaxMarks, 0.01)

        // Edit first criterion
        val crit1 = viewModel.uiState.value.criteria.first { it.name == "System Architecture" }
        viewModel.addOrEditCriterion(
            id = crit1.id,
            name = "System Architecture & API Plan",
            description = "Detailed schema & API contracts",
            maxMarks = 25.0,
            displayOrder = 1,
            onSuccess = { addSuccess = true }
        )
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.criteria.size)
        assertEquals(40.0, viewModel.uiState.value.totalMaxMarks, 0.01)
    }

    @Test
    fun testReviewDetails_deleteCriterion() = runTest {
        advanceUntilIdle()

        viewModel.addOrEditCriterion(
            id = null,
            name = "Temporary Criterion",
            description = null,
            maxMarks = 10.0,
            displayOrder = 1,
            onSuccess = { }
        )
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.criteria.size)
        val crit = viewModel.uiState.value.criteria.first()

        viewModel.deleteCriterion(crit.id)
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.criteria.size)
        assertEquals(0.0, viewModel.uiState.value.totalMaxMarks, 0.01)
    }

    @Test
    fun testReviewDetails_scheduleTeam_preventsGuideConflict() = runTest {
        advanceUntilIdle()

        var scheduleSuccess = false

        // t_alpha has guide fac_1_guide (Dr. Rajesh Kumar)
        // p_1 has fac_1_guide assigned!
        // Attempting to assign t_alpha to p_1 must fail with conflict!
        viewModel.scheduleTeam(
            id = null,
            teamId = "t_alpha",
            panelId = "p_1",
            scheduledDate = "2026-04-10",
            startTime = "10:00:00",
            endTime = "10:30:00",
            location = "Room 302",
            onSuccess = { scheduleSuccess = true }
        )
        advanceUntilIdle()

        assertFalse(scheduleSuccess)
        val error = viewModel.uiState.value.errorMessage
        assertNotNull(error)
        assertTrue(error!!.contains("Conflict") && error.contains("project guide"))

        // Assigning t_alpha to p_2 (where guide is fac_2_guide) should succeed!
        viewModel.scheduleTeam(
            id = null,
            teamId = "t_alpha",
            panelId = "p_2",
            scheduledDate = "2026-04-10",
            startTime = "10:00:00",
            endTime = "10:30:00",
            location = "Room 302",
            onSuccess = { scheduleSuccess = true }
        )
        advanceUntilIdle()

        assertTrue(scheduleSuccess)
        assertEquals(1, viewModel.uiState.value.schedules.size)
        assertEquals("p_2", viewModel.uiState.value.schedules.first().panelId)
    }

    @Test
    fun testReviewDetails_scheduleTeam_preventsFacultyOverlap() = runTest {
        advanceUntilIdle()

        // Create Panel C with fac_2_guide
        val panelC = ReviewPanel(
            id = "p_3",
            reviewRoundId = testRoundId,
            name = "Panel C",
            facultyMembers = listOf(
                PanelFacultyMember(
                    id = "pf_3",
                    facultyId = "fac_2_guide", // Same faculty as in Panel B
                    facultyName = "Prof. Sneha Patel",
                    facultyEmail = "sneha.patel@marwadieducation.edu.in",
                    role = "reviewer"
                )
            )
        )
        fakeReviewRepo.panels.add(panelC)

        // Schedule Session 1 with Panel B from 10:00 to 10:30
        var sched1Success = false
        viewModel.scheduleTeam(
            id = null,
            teamId = "t_alpha",
            panelId = "p_2",
            scheduledDate = "2026-04-10",
            startTime = "10:00:00",
            endTime = "10:30:00",
            location = "Room 302",
            onSuccess = { sched1Success = true }
        )
        advanceUntilIdle()
        assertTrue(sched1Success)

        val teamGamma = EligibleReviewTeam(
            teamId = "t_gamma",
            teamName = "Gamma Team",
            projectTitle = "Autonomous Robotics",
            guideId = "fac_3_guide",
            guideName = "Dr. Amit Trivedi"
        )
        fakeReviewRepo.eligibleTeams.add(teamGamma)

        // Attempt to schedule Session 2 with Panel C (which also has Prof. Sneha Patel) at overlapping time: 10:15 to 10:45
        var sched2Success = false
        viewModel.scheduleTeam(
            id = null,
            teamId = "t_gamma",
            panelId = "p_3",
            scheduledDate = "2026-04-10",
            startTime = "10:15:00",
            endTime = "10:45:00",
            location = "Room 304",
            onSuccess = { sched2Success = true }
        )
        advanceUntilIdle()

        assertFalse(sched2Success)
        val error = viewModel.uiState.value.errorMessage
        assertNotNull(error)
        assertTrue(error!!.contains("Schedule Conflict") && error.contains("already assigned"))
    }

    @Test
    fun testReviewDetails_validateAndPublishReview() = runTest {
        advanceUntilIdle()

        // 1. Initial validation should fail because no criteria and no teams scheduled
        viewModel.validateReview { validation ->
            assertFalse(validation.isValid)
            assertTrue(validation.missingRequirements.isNotEmpty())
        }
        advanceUntilIdle()

        // 2. Add Criterion
        viewModel.addOrEditCriterion(
            id = null,
            name = "Project Understanding",
            description = null,
            maxMarks = 20.0,
            displayOrder = 1,
            onSuccess = { }
        )
        advanceUntilIdle()

        // 3. Schedule Team t_alpha with Panel p_2
        viewModel.scheduleTeam(
            id = null,
            teamId = "t_alpha",
            panelId = "p_2",
            scheduledDate = "2026-04-10",
            startTime = "10:00:00",
            endTime = "10:30:00",
            location = "Room 302",
            onSuccess = { }
        )
        advanceUntilIdle()

        // 4. Validate again -> Now all requirements are met!
        var isValidated = false
        viewModel.validateReview { validation ->
            isValidated = validation.isValid
            assertTrue(validation.hasCriteria)
            assertTrue(validation.hasAssignedTeams)
            assertTrue(validation.hasConfiguredPanels)
            assertTrue(validation.hasAllTeamsScheduled)
            assertEquals(0, validation.missingRequirements.size)
        }
        advanceUntilIdle()
        assertTrue(isValidated)

        // 5. Publish
        var publishSuccess = false
        viewModel.publishReview {
            publishSuccess = true
        }
        advanceUntilIdle()

        assertTrue(publishSuccess)
        val published = fakeReviewRepo.rounds.first { it.id == testRoundId }
        assertEquals("published", published.status)
    }
}
