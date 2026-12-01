package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.ReviewRepository
import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.EligibleReviewTeam
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.HodDashboardOverview
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import com.marwadiuniversity.projam.model.PanelFacultyMember
import com.marwadiuniversity.projam.model.ReviewDashboardStats
import com.marwadiuniversity.projam.model.ReviewPanel
import com.marwadiuniversity.projam.model.ReviewRound
import com.marwadiuniversity.projam.model.ReviewRoundStatus
import com.marwadiuniversity.projam.model.ReviewRoundValidation
import com.marwadiuniversity.projam.model.ReviewTeamSchedule
import com.marwadiuniversity.projam.model.UserDirectoryItem
import com.marwadiuniversity.projam.ui.ReviewDashboardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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
class ReviewDashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeReviewRepo: FakeReviewRepository
    private lateinit var fakeHodRepo: FakeHodRepository
    private lateinit var viewModel: ReviewDashboardViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeReviewRepo = FakeReviewRepository()
        fakeHodRepo = FakeHodRepository()
        viewModel = ReviewDashboardViewModel(fakeReviewRepo, fakeHodRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testReviewDashboard_loadsStatsAndRounds() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(3, state.stats.totalReviewRounds)
        assertEquals(1, state.stats.draftReviewRounds)
        assertEquals(1, state.stats.publishedReviewRounds)
        assertEquals(3, state.reviewRounds.size)
        assertEquals("Review 1 - Architecture & Scope", state.reviewRounds[0].name)
    }

    @Test
    fun testReviewDashboard_filterByStatus() = runTest {
        advanceUntilIdle()

        viewModel.filterByStatus("draft")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("draft", state.selectedStatusFilter)
        assertEquals(1, state.reviewRounds.size)
        assertEquals(ReviewRoundStatus.DRAFT, state.reviewRounds[0].reviewStatus)
    }

    @Test
    fun testReviewDashboard_searchQueryFilter() = runTest {
        advanceUntilIdle()

        viewModel.searchReviews("Progress")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.reviewRounds.size)
        assertTrue(state.reviewRounds[0].name.contains("Progress"))
    }

    @Test
    fun testReviewDashboard_createDraftRound_validatesDatesAndSequence() = runTest {
        advanceUntilIdle()

        var successCalled = false
        // Attempt with end date earlier than start date
        viewModel.createOrEditReviewRound(
            id = null,
            departmentId = "dept_ce",
            academicPeriodId = "period_ay25",
            name = "Invalid Dates Round",
            description = null,
            reviewNumber = 4,
            startDate = "2026-05-10",
            endDate = "2026-05-01",
            onSuccess = { successCalled = true }
        )
        advanceUntilIdle()

        assertFalse(successCalled)
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("End date cannot be earlier"))

        // Create valid round
        viewModel.createOrEditReviewRound(
            id = null,
            departmentId = "dept_ce",
            academicPeriodId = "period_ay25",
            name = "Final Project Defense",
            description = "Final comprehensive evaluation",
            reviewNumber = 4,
            startDate = "2026-05-10",
            endDate = "2026-05-12",
            onSuccess = { successCalled = true }
        )
        advanceUntilIdle()

        assertTrue(successCalled)
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(4, viewModel.uiState.value.reviewRounds.size)
    }

    @Test
    fun testReviewDashboard_cancelReviewRound() = runTest {
        advanceUntilIdle()

        var cancelSuccess = false
        val roundToCancel = viewModel.uiState.value.reviewRounds.first { it.status == "draft" }

        viewModel.cancelReviewRound(roundToCancel.id, reason = "Postponed by Department") {
            cancelSuccess = true
        }
        advanceUntilIdle()

        assertTrue(cancelSuccess)
        val updated = fakeReviewRepo.rounds.first { it.id == roundToCancel.id }
        assertEquals("cancelled", updated.status)
    }
}

class FakeReviewRepository : ReviewRepository {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)

    val rounds = mutableListOf(
        ReviewRound(
            id = "r_1",
            departmentId = "dept_ce",
            departmentName = "Computer Engineering",
            academicPeriodId = "period_1",
            academicPeriodName = "2025-26 Even Semester",
            name = "Review 1 - Architecture & Scope",
            reviewNumber = 1,
            startDate = "2026-03-10",
            endDate = "2026-03-12",
            status = "published",
            assignedTeamsCount = 4,
            assignedFacultyCount = 2,
            totalCriteriaCount = 3,
            totalMaxMarks = 40.0
        ),
        ReviewRound(
            id = "r_2",
            departmentId = "dept_ce",
            departmentName = "Computer Engineering",
            academicPeriodId = "period_1",
            academicPeriodName = "2025-26 Even Semester",
            name = "Mid-Semester Progress Review",
            reviewNumber = 2,
            startDate = "2026-04-10",
            endDate = "2026-04-12",
            status = "draft",
            assignedTeamsCount = 2,
            assignedFacultyCount = 2,
            totalCriteriaCount = 2,
            totalMaxMarks = 30.0
        ),
        ReviewRound(
            id = "r_0",
            departmentId = "dept_ce",
            departmentName = "Computer Engineering",
            academicPeriodId = "period_1",
            academicPeriodName = "2025-26 Even Semester",
            name = "Review 0 - Topic Selection",
            reviewNumber = 0,
            startDate = "2026-01-10",
            endDate = "2026-01-12",
            status = "completed",
            assignedTeamsCount = 6,
            assignedFacultyCount = 3,
            totalCriteriaCount = 2,
            totalMaxMarks = 20.0
        )
    )

    val criteria = mutableListOf<EvaluationCriterion>()
    val schedules = mutableListOf<ReviewTeamSchedule>()
    val panels = mutableListOf<ReviewPanel>()
    val eligibleTeams = mutableListOf<EligibleReviewTeam>()

    override suspend fun getReviewDashboardStats(
        departmentId: String?,
        academicPeriodId: String?
    ): Result<ReviewDashboardStats> {
        return Result.success(
            ReviewDashboardStats(
                totalReviewRounds = rounds.size,
                draftReviewRounds = rounds.count { it.status == "draft" },
                scheduledReviewRounds = 1,
                publishedReviewRounds = rounds.count { it.status == "published" },
                completedReviewRounds = rounds.count { it.status == "completed" },
                totalTeamsAssignedUpcoming = 4
            )
        )
    }

    override suspend fun getReviewRounds(
        departmentId: String?,
        academicPeriodId: String?,
        status: String?,
        query: String?
    ): Result<List<ReviewRound>> {
        var list = rounds.toList()
        if (!status.isNullOrBlank() && status != "all") {
            list = list.filter { it.status.equals(status, ignoreCase = true) }
        }
        if (!query.isNullOrBlank()) {
            val q = query.lowercase()
            list = list.filter { it.name.lowercase().contains(q) }
        }
        return Result.success(list)
    }

    override suspend fun upsertReviewRound(
        id: String?,
        departmentId: String?,
        academicPeriodId: String?,
        name: String,
        description: String?,
        reviewNumber: Int,
        startDate: String,
        endDate: String
    ): Result<ReviewRound> {
        if (endDate < startDate) {
            return Result.failure(IllegalArgumentException("End date cannot be earlier than start date."))
        }
        val roundId = id ?: "r_${System.currentTimeMillis()}"
        val round = ReviewRound(
            id = roundId,
            departmentId = departmentId ?: "dept_ce",
            departmentName = "Computer Engineering",
            academicPeriodId = academicPeriodId ?: "period_1",
            academicPeriodName = "2025-26 Even Semester",
            name = name,
            description = description,
            reviewNumber = reviewNumber,
            startDate = startDate,
            endDate = endDate,
            status = "draft"
        )
        rounds.add(round)
        _events.tryEmit("review_rounds_changed")
        return Result.success(round)
    }

    override suspend fun cancelReviewRound(reviewRoundId: String, reason: String?): Result<Boolean> {
        val idx = rounds.indexOfFirst { it.id == reviewRoundId }
        if (idx >= 0) {
            rounds[idx] = rounds[idx].copy(status = "cancelled")
            _events.tryEmit("review_rounds_changed")
            return Result.success(true)
        }
        return Result.failure(IllegalArgumentException("Round not found"))
    }

    override suspend fun getEvaluationCriteria(reviewRoundId: String): Result<List<EvaluationCriterion>> {
        return Result.success(criteria.filter { it.reviewRoundId == reviewRoundId })
    }

    override suspend fun upsertEvaluationCriterion(
        id: String?,
        reviewRoundId: String,
        name: String,
        description: String?,
        maxMarks: Double,
        displayOrder: Int
    ): Result<EvaluationCriterion> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Criterion name cannot be empty."))
        if (maxMarks <= 0) return Result.failure(IllegalArgumentException("Maximum marks must be positive."))
        val critId = id ?: java.util.UUID.randomUUID().toString()
        val crit = EvaluationCriterion(critId, reviewRoundId, name, description, maxMarks, displayOrder)
        criteria.removeAll { it.id == critId }
        criteria.add(crit)
        _events.tryEmit("criteria_changed")
        return Result.success(crit)
    }

    override suspend fun deleteEvaluationCriterion(id: String, reviewRoundId: String): Result<Boolean> {
        criteria.removeAll { it.id == id && it.reviewRoundId == reviewRoundId }
        _events.tryEmit("criteria_changed")
        return Result.success(true)
    }

    override suspend fun reorderEvaluationCriteria(
        reviewRoundId: String,
        orderedCriterionIds: List<String>
    ): Result<List<EvaluationCriterion>> {
        val reordered = orderedCriterionIds.mapIndexedNotNull { index, cid ->
            criteria.firstOrNull { it.id == cid }?.copy(displayOrder = index + 1)
        }
        _events.tryEmit("criteria_changed")
        return Result.success(reordered)
    }

    override suspend fun getEligibleTeamsForReview(
        reviewRoundId: String,
        query: String?
    ): Result<List<EligibleReviewTeam>> {
        return Result.success(eligibleTeams)
    }

    override suspend fun getReviewTeamSchedules(reviewRoundId: String): Result<List<ReviewTeamSchedule>> {
        return Result.success(schedules.filter { it.reviewRoundId == reviewRoundId })
    }

    override suspend fun scheduleReviewTeam(
        id: String?,
        reviewRoundId: String,
        teamId: String,
        panelId: String?,
        scheduledDate: String,
        startTime: String,
        endTime: String,
        location: String
    ): Result<ReviewTeamSchedule> {
        if (endTime <= startTime) return Result.failure(IllegalArgumentException("End time must be later than start time."))

        // Guide conflict check
        val team = eligibleTeams.firstOrNull { it.teamId == teamId }
        val panel = panels.firstOrNull { it.id == panelId }
        if (team?.guideId != null && panel?.facultyMembers?.any { it.facultyId == team.guideId } == true) {
            return Result.failure(IllegalStateException("Conflict: The team's project guide cannot be a reviewer on their assigned review panel."))
        }

        // Faculty overlap check
        if (panel != null) {
            val overlapping = schedules.firstOrNull { other ->
                other.id != id && other.scheduledDate == scheduledDate &&
                        ((startTime < other.endTime) && (endTime > other.startTime)) &&
                        panel.facultyMembers.any { fm ->
                            panels.firstOrNull { it.id == other.panelId }?.facultyMembers?.any { it.facultyId == fm.facultyId } == true
                        }
            }
            if (overlapping != null) {
                return Result.failure(IllegalStateException("Schedule Conflict: Reviewer is already assigned to a review session at this time."))
            }
        }

        val schedId = id ?: java.util.UUID.randomUUID().toString()
        val sched = ReviewTeamSchedule(
            id = schedId,
            reviewRoundId = reviewRoundId,
            teamId = teamId,
            teamName = team?.teamName ?: "Team $teamId",
            panelId = panelId,
            panelName = panel?.name,
            scheduledDate = scheduledDate,
            startTime = startTime,
            endTime = endTime,
            location = location
        )
        schedules.removeAll { it.id == schedId || (it.reviewRoundId == reviewRoundId && it.teamId == teamId) }
        schedules.add(sched)
        _events.tryEmit("schedules_changed")
        return Result.success(sched)
    }

    override suspend fun removeTeamFromReview(reviewRoundId: String, teamId: String): Result<Boolean> {
        schedules.removeAll { it.reviewRoundId == reviewRoundId && it.teamId == teamId }
        _events.tryEmit("schedules_changed")
        return Result.success(true)
    }

    override suspend fun getReviewPanels(reviewRoundId: String): Result<List<ReviewPanel>> {
        return Result.success(panels.filter { it.reviewRoundId == reviewRoundId })
    }

    override suspend fun upsertReviewPanel(
        id: String?,
        reviewRoundId: String,
        name: String,
        description: String?
    ): Result<ReviewPanel> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Panel name cannot be empty."))
        val panelId = id ?: java.util.UUID.randomUUID().toString()
        val panel = ReviewPanel(panelId, reviewRoundId, name, description)
        panels.removeAll { it.id == panelId }
        panels.add(panel)
        _events.tryEmit("panels_changed")
        return Result.success(panel)
    }

    override suspend fun deleteReviewPanel(panelId: String): Result<Boolean> {
        panels.removeAll { it.id == panelId }
        _events.tryEmit("panels_changed")
        return Result.success(true)
    }

    override suspend fun assignFacultyToPanel(
        panelId: String,
        facultyId: String,
        role: String
    ): Result<PanelFacultyMember> {
        val panelIdx = panels.indexOfFirst { it.id == panelId }
        if (panelIdx >= 0) {
            val member = PanelFacultyMember(
                id = "pf_${java.util.UUID.randomUUID()}",
                facultyId = facultyId,
                facultyName = "Faculty $facultyId",
                facultyEmail = "faculty@marwadieducation.edu.in",
                role = role
            )
            val updatedMembers = panels[panelIdx].facultyMembers.filter { it.facultyId != facultyId } + member
            panels[panelIdx] = panels[panelIdx].copy(facultyMembers = updatedMembers)
            _events.tryEmit("panels_changed")
            return Result.success(member)
        }
        return Result.failure(IllegalArgumentException("Panel not found"))
    }

    override suspend fun removeFacultyFromPanel(panelId: String, facultyId: String): Result<Boolean> {
        val panelIdx = panels.indexOfFirst { it.id == panelId }
        if (panelIdx >= 0) {
            val updatedMembers = panels[panelIdx].facultyMembers.filter { it.facultyId != facultyId }
            panels[panelIdx] = panels[panelIdx].copy(facultyMembers = updatedMembers)
            _events.tryEmit("panels_changed")
            return Result.success(true)
        }
        return Result.failure(IllegalArgumentException("Panel not found"))
    }

    override suspend fun validateReviewRound(reviewRoundId: String): Result<ReviewRoundValidation> {
        val c = criteria.filter { it.reviewRoundId == reviewRoundId }
        val s = schedules.filter { it.reviewRoundId == reviewRoundId }
        val p = panels.filter { it.reviewRoundId == reviewRoundId }

        val missing = mutableListOf<String>()
        val conflicts = mutableListOf<String>()

        if (c.isEmpty()) missing.add("Configure at least one evaluation criterion")
        if (s.isEmpty()) missing.add("Assign at least one team to this review round")
        if (p.isEmpty()) missing.add("Create at least one review panel with assigned faculty reviewers")
        if (p.any { it.facultyMembers.isEmpty() }) missing.add("Review panel has no faculty reviewers assigned")
        if (s.any { it.panelId == null || it.location.isBlank() }) missing.add("Assigned team lacks a review panel or location")

        return Result.success(
            ReviewRoundValidation(
                isValid = missing.isEmpty() && conflicts.isEmpty(),
                hasValidDetails = true,
                hasCriteria = c.isNotEmpty(),
                hasAssignedTeams = s.isNotEmpty(),
                hasConfiguredPanels = p.isNotEmpty() && p.all { it.facultyMembers.isNotEmpty() },
                hasAllTeamsScheduled = s.isNotEmpty() && s.none { it.panelId == null },
                missingRequirements = missing,
                schedulingConflicts = conflicts
            )
        )
    }

    override suspend fun publishReviewRound(reviewRoundId: String): Result<ReviewRound> {
        val valResult = validateReviewRound(reviewRoundId).getOrNull()
        if (valResult != null && !valResult.isValid) {
            return Result.failure(IllegalStateException("Cannot publish review round. Requirements pending."))
        }
        val idx = rounds.indexOfFirst { it.id == reviewRoundId }
        if (idx >= 0) {
            val pub = rounds[idx].copy(status = "published")
            rounds[idx] = pub
            _events.tryEmit("review_rounds_changed")
            return Result.success(pub)
        }
        return Result.failure(IllegalArgumentException("Round not found"))
    }

    override fun observeReviewRealtime(): Flow<String> = _events.asSharedFlow()
}
