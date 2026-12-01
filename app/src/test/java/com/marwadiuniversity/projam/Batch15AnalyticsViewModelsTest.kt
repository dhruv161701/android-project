package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.ReportType
import com.marwadiuniversity.projam.ui.AuditLogsUiState
import com.marwadiuniversity.projam.ui.AuditLogsViewModel
import com.marwadiuniversity.projam.ui.DeliverableAnalyticsUiState
import com.marwadiuniversity.projam.ui.DeliverableAnalyticsViewModel
import com.marwadiuniversity.projam.ui.FacultyWorkloadAnalyticsUiState
import com.marwadiuniversity.projam.ui.FacultyWorkloadAnalyticsViewModel
import com.marwadiuniversity.projam.ui.HodAnalyticsOverviewUiState
import com.marwadiuniversity.projam.ui.HodAnalyticsOverviewViewModel
import com.marwadiuniversity.projam.ui.ProjectProgressAnalyticsUiState
import com.marwadiuniversity.projam.ui.ProjectProgressAnalyticsViewModel
import com.marwadiuniversity.projam.ui.ReportsExportUiState
import com.marwadiuniversity.projam.ui.ReportsExportViewModel
import com.marwadiuniversity.projam.ui.ReviewAnalyticsUiState
import com.marwadiuniversity.projam.ui.ReviewAnalyticsViewModel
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
class Batch15AnalyticsViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeAnalyticsRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeAnalyticsRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testHodAnalyticsOverviewViewModel_loadsSummaryAndFiltersSuccessfully() = runTest {
        val viewModel = HodAnalyticsOverviewViewModel(fakeRepo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is HodAnalyticsOverviewUiState.Success)
        val success = state as HodAnalyticsOverviewUiState.Success

        assertEquals(184, success.summary.totalStudents)
        assertEquals(18, success.summary.totalFaculty)
        assertEquals(36, success.summary.activeTeams)
        assertEquals(36, success.summary.activeProjects)
        assertEquals(33, success.summary.projectsWithGuide)
        assertEquals(3, success.summary.projectsWithoutGuide)
        assertEquals(2, success.departments.size)

        // Select department filter
        viewModel.selectDepartment("dept_ict")
        advanceUntilIdle()
        val updatedState = viewModel.uiState.value as HodAnalyticsOverviewUiState.Success
        assertEquals("dept_ict", updatedState.selectedDepartmentId)
    }

    @Test
    fun testProjectProgressAnalyticsViewModel_filteringAndSearch() = runTest {
        val viewModel = ProjectProgressAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ProjectProgressAnalyticsUiState.Success)
        val success = state as ProjectProgressAnalyticsUiState.Success

        assertEquals(2, success.totalProjectsCount)
        assertEquals(1, success.stalledProjectsCount)
        assertEquals(1, success.overdueTasksCount)

        // Search filter
        viewModel.setSearchQuery("Solaris")
        advanceUntilIdle()
        val searchedState = viewModel.uiState.value as ProjectProgressAnalyticsUiState.Success
        assertEquals(1, searchedState.filteredProjects.size)
        assertEquals("Solaris Tech", searchedState.filteredProjects.first().teamName)

        // Toggle Stalled Only
        viewModel.setSearchQuery("")
        viewModel.toggleStalledOnly(true)
        advanceUntilIdle()
        val stalledState = viewModel.uiState.value as ProjectProgressAnalyticsUiState.Success
        assertEquals(1, stalledState.filteredProjects.size)
        assertTrue(stalledState.filteredProjects.first().isStalled)
    }

    @Test
    fun testFacultyWorkloadAnalyticsViewModel_capacityFilters() = runTest {
        val viewModel = FacultyWorkloadAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is FacultyWorkloadAnalyticsUiState.Success)
        val success = state as FacultyWorkloadAnalyticsUiState.Success

        assertEquals(2, success.totalFacultyCount)
        assertEquals(6, success.totalMentorCapacity)
        assertEquals(5, success.totalAssignedTeams)

        // Capacity filter: At Capacity
        viewModel.setCapacityFilter("AT_CAPACITY")
        advanceUntilIdle()
        val atCapState = viewModel.uiState.value as FacultyWorkloadAnalyticsUiState.Success
        assertEquals(1, atCapState.filteredFaculty.size)
        assertEquals("Dr. Rajesh Varma", atCapState.filteredFaculty.first().facultyName)

        // Capacity filter: Available
        viewModel.setCapacityFilter("AVAILABLE")
        advanceUntilIdle()
        val availState = viewModel.uiState.value as FacultyWorkloadAnalyticsUiState.Success
        assertEquals(1, availState.filteredFaculty.size)
        assertEquals("Prof. Sneha Patel", availState.filteredFaculty.first().facultyName)
    }

    @Test
    fun testReviewAnalyticsViewModel_loadsBreakdownsAndProgress() = runTest {
        val viewModel = ReviewAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ReviewAnalyticsUiState.Success)
        val success = state as ReviewAnalyticsUiState.Success

        assertEquals(5, success.reviewData.totalRounds)
        assertEquals(2, success.filteredRounds.size)
        assertEquals(88, success.reviewData.overallEvaluationCompletionPercentage)

        // Filter status to in_progress
        viewModel.setStatusFilter("in_progress")
        val filteredState = viewModel.uiState.value as ReviewAnalyticsUiState.Success
        assertEquals(1, filteredState.filteredRounds.size)
        assertEquals("Review 2 — Midterm Implementation", filteredState.filteredRounds.first().roundTitle)
    }

    @Test
    fun testDeliverableAnalyticsViewModel_complianceAndOverdue() = runTest {
        val viewModel = DeliverableAnalyticsViewModel(fakeRepo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is DeliverableAnalyticsUiState.Success)
        val success = state as DeliverableAnalyticsUiState.Success

        assertEquals(72, success.deliverableData.totalRequiredDeliverables)
        assertEquals(62, success.deliverableData.complianceRatePercentage)
        assertEquals(1, success.filteredOverdueList.size)
        assertEquals("Midterm Progress Report", success.filteredOverdueList.first().deliverableTitle)
    }

    @Test
    fun testAuditLogsViewModel_actionAndEntityFilters() = runTest {
        val viewModel = AuditLogsViewModel(fakeRepo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is AuditLogsUiState.Success)
        val success = state as AuditLogsUiState.Success

        assertEquals(2, success.allLogs.size)

        // Action filter
        viewModel.setActionFilter("publish_results")
        advanceUntilIdle()
        val filtered = viewModel.uiState.value as AuditLogsUiState.Success
        assertEquals(1, filtered.filteredLogs.size)
        assertEquals("publish_results", filtered.filteredLogs.first().action)
    }

    @Test
    fun testReportsExportViewModel_loadPreviewAndFormatSelection() = runTest {
        val viewModel = ReportsExportViewModel(fakeRepo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ReportsExportUiState.Ready)
        val ready = state as ReportsExportUiState.Ready

        assertEquals(11, ready.availableReportTypes.size)
        assertEquals(ReportType.STUDENT_DIRECTORY, ready.selectedReportType)
        assertNotNull(ready.previewPayload)
        assertEquals("Test Student Directory Report", ready.previewPayload?.title)

        // Switch format to PDF
        viewModel.setExportFormat("PDF")
        val pdfState = viewModel.uiState.value as ReportsExportUiState.Ready
        assertEquals("PDF", pdfState.selectedFormat)

        // Switch report type
        viewModel.selectReportType(ReportType.FACULTY_WORKLOAD)
        advanceUntilIdle()
        val workloadState = viewModel.uiState.value as ReportsExportUiState.Ready
        assertEquals(ReportType.FACULTY_WORKLOAD, workloadState.selectedReportType)
        assertEquals("Test Faculty Workload Report", workloadState.previewPayload?.title)
    }
}
