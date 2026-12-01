package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.AuditLogItem
import com.marwadiuniversity.projam.model.DeliverableAnalyticsData
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.FacultyWorkloadAnalytics
import com.marwadiuniversity.projam.model.HodAnalyticsSummary
import com.marwadiuniversity.projam.model.OverdueSubmissionItem
import com.marwadiuniversity.projam.model.ProjectProgressAnalytics
import com.marwadiuniversity.projam.model.ReportDataPayload
import com.marwadiuniversity.projam.model.ReportExportRequest
import com.marwadiuniversity.projam.model.ReportType
import com.marwadiuniversity.projam.model.ReviewAnalyticsData
import com.marwadiuniversity.projam.model.ReviewRoundAnalyticsItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class FakeAnalyticsRepository : AnalyticsRepository {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)

    var returnError: Boolean = false

    val departments = mutableListOf(
        Department("dept_ict", "ICT", "Information & Communication Tech", "Faculty of Engineering", true, 184, 18),
        Department("dept_ce", "CE", "Computer Engineering", "Department of Computer Engineering", true, 240, 24)
    )

    val academicPeriods = mutableListOf(
        AcademicPeriod("period_2026_even", "dept_ict", "Spring 2026", "2026-EVEN", "2026-01-05", "2026-05-30", true, 14, 14),
        AcademicPeriod("period_2025_odd", "dept_ict", "Fall 2025", "2025-ODD", "2025-07-15", "2025-12-10", false, 12, 12)
    )

    var hodSummary = HodAnalyticsSummary(
        totalStudents = 184,
        totalFaculty = 18,
        activeTeams = 36,
        activeProjects = 36,
        projectsWithoutGuide = 3,
        projectsWithGuide = 33,
        completedProjects = 8,
        pendingGuideRequests = 4,
        activeReviewRounds = 2,
        completedReviewRounds = 3,
        pendingEvaluations = 6,
        publishedResults = 28,
        pendingDeliverableSubmissions = 7,
        overdueSubmissions = 2,
        departmentName = "Information & Communication Technology",
        academicPeriodName = "Spring 2026 (Sem 8)"
    )

    val projectProgressList = mutableListOf(
        ProjectProgressAnalytics(
            projectId = "proj_01",
            projectTitle = "Projam Autonomous Platform",
            teamId = "team_alpha",
            teamName = "Team Alpha Coders",
            guideName = "Dr. Rajesh Varma",
            academicPeriodName = "Spring 2026",
            status = "in_progress",
            completedTasksCount = 18,
            totalTasksCount = 20,
            deliverableStatus = "accepted",
            lastActivityDate = "Today, 10:30 AM",
            isStalled = false,
            hasOverdueTasks = false
        ),
        ProjectProgressAnalytics(
            projectId = "proj_03",
            projectTitle = "Decentralized Energy Trading",
            teamId = "team_sol",
            teamName = "Solaris Tech",
            guideName = "Prof. Ankit Mehta",
            academicPeriodName = "Spring 2026",
            status = "in_progress",
            completedTasksCount = 4,
            totalTasksCount = 15,
            deliverableStatus = "revision_requested",
            lastActivityDate = "3 days ago",
            isStalled = true,
            hasOverdueTasks = true
        )
    )

    val facultyWorkloadList = mutableListOf(
        FacultyWorkloadAnalytics(
            facultyId = "fac_01",
            facultyName = "Dr. Rajesh Varma",
            department = "ICT",
            designation = "Associate Professor",
            assignedTeamsCount = 3,
            maxTeamsCapacity = 3,
            availableCapacity = 0,
            pendingGuideRequestsCount = 1,
            recordedMeetingsCount = 9,
            reviewResponsibilitiesCount = 4,
            pendingReviewEvaluationsCount = 1
        ),
        FacultyWorkloadAnalytics(
            facultyId = "fac_02",
            facultyName = "Prof. Sneha Patel",
            department = "ICT",
            designation = "Assistant Professor",
            assignedTeamsCount = 2,
            maxTeamsCapacity = 3,
            availableCapacity = 1,
            pendingGuideRequestsCount = 2,
            recordedMeetingsCount = 6,
            reviewResponsibilitiesCount = 3,
            pendingReviewEvaluationsCount = 0
        )
    )

    var reviewAnalyticsData = ReviewAnalyticsData(
        totalRounds = 5,
        activeRounds = 2,
        completedRounds = 3,
        totalScheduledTeams = 36,
        totalCompletedEvaluations = 64,
        totalPendingEvaluations = 8,
        totalPublishedResults = 28,
        totalUnpublishedResults = 8,
        roundBreakdowns = listOf(
            ReviewRoundAnalyticsItem(
                roundId = "round_01",
                roundTitle = "Review 1 — Architecture & SRS",
                status = "completed",
                scheduledTeamsCount = 36,
                completedEvaluationsCount = 36,
                pendingEvaluationsCount = 0,
                publishedResultsCount = 36,
                averageScore = 84.5
            ),
            ReviewRoundAnalyticsItem(
                roundId = "round_02",
                roundTitle = "Review 2 — Midterm Implementation",
                status = "in_progress",
                scheduledTeamsCount = 36,
                completedEvaluationsCount = 28,
                pendingEvaluationsCount = 8,
                publishedResultsCount = 20,
                averageScore = 78.2
            )
        )
    )

    var deliverableAnalyticsData = DeliverableAnalyticsData(
        totalRequiredDeliverables = 72,
        submittedCount = 54,
        pendingCount = 14,
        lateCount = 4,
        revisionRequestedCount = 5,
        acceptedCount = 45,
        rejectedCount = 2,
        overdueSubmissions = listOf(
            OverdueSubmissionItem(
                submissionId = "sub_overdue_1",
                deliverableId = "del_02",
                deliverableTitle = "Midterm Progress Report",
                teamId = "team_sol",
                teamName = "Solaris Tech",
                projectTitle = "Decentralized Energy Trading",
                guideName = "Prof. Ankit Mehta",
                deadline = "2026-03-25 23:59",
                currentStatus = "overdue",
                submittedAt = null
            )
        )
    )

    val auditLogsList = mutableListOf(
        AuditLogItem(
            id = "log_01",
            actorId = "hod_ict_1",
            actorName = "Dr. Amit Roy",
            actorRole = "HOD",
            action = "publish_results",
            targetType = "review_round",
            targetId = "round_01",
            details = "Published 36 student evaluation scores for Review 1 with batch verification.",
            createdAt = "2026-03-26 11:30"
        ),
        AuditLogItem(
            id = "log_02",
            actorId = "fac_01",
            actorName = "Dr. Rajesh Varma",
            actorRole = "FACULTY_GUIDE",
            action = "accept_guide_request",
            targetType = "project",
            targetId = "proj_01",
            details = "Accepted mentorship request for Team Alpha Coders.",
            createdAt = "2026-03-26 09:15"
        )
    )

    override suspend fun getDepartments(): Result<List<Department>> {
        if (returnError) return Result.failure(Exception("Test error"))
        return Result.success(departments)
    }

    override suspend fun getAcademicPeriods(departmentId: String?): Result<List<AcademicPeriod>> {
        if (returnError) return Result.failure(Exception("Test error"))
        val filtered = if (departmentId != null) academicPeriods.filter { it.departmentId == null || it.departmentId == departmentId } else academicPeriods
        return Result.success(filtered)
    }

    override suspend fun getHodAnalyticsSummary(departmentId: String?, academicPeriodId: String?): Result<HodAnalyticsSummary> {
        if (returnError) return Result.failure(Exception("Test error"))
        return Result.success(hodSummary)
    }

    override suspend fun getProjectProgressAnalytics(
        departmentId: String?,
        academicPeriodId: String?,
        status: String?
    ): Result<List<ProjectProgressAnalytics>> {
        if (returnError) return Result.failure(Exception("Test error"))
        val filtered = if (!status.isNullOrBlank() && status != "ALL") {
            projectProgressList.filter { it.status.equals(status, ignoreCase = true) }
        } else projectProgressList
        return Result.success(filtered)
    }

    override suspend fun getFacultyWorkloadAnalytics(
        departmentId: String?,
        academicPeriodId: String?
    ): Result<List<FacultyWorkloadAnalytics>> {
        if (returnError) return Result.failure(Exception("Test error"))
        return Result.success(facultyWorkloadList)
    }

    override suspend fun getReviewAnalytics(
        departmentId: String?,
        academicPeriodId: String?,
        roundId: String?
    ): Result<ReviewAnalyticsData> {
        if (returnError) return Result.failure(Exception("Test error"))
        return Result.success(reviewAnalyticsData)
    }

    override suspend fun getDeliverableAnalytics(
        departmentId: String?,
        academicPeriodId: String?
    ): Result<DeliverableAnalyticsData> {
        if (returnError) return Result.failure(Exception("Test error"))
        return Result.success(deliverableAnalyticsData)
    }

    override suspend fun getAuditLogs(
        query: String?,
        actionFilter: String?,
        entityFilter: String?,
        page: Int,
        pageSize: Int
    ): Result<List<AuditLogItem>> {
        if (returnError) return Result.failure(Exception("Test error"))
        var list = auditLogsList.toList()
        if (!actionFilter.isNullOrBlank() && actionFilter != "ALL") {
            list = list.filter { it.action.equals(actionFilter, ignoreCase = true) }
        }
        if (!entityFilter.isNullOrBlank() && entityFilter != "ALL") {
            list = list.filter { it.targetType.equals(entityFilter, ignoreCase = true) }
        }
        if (!query.isNullOrBlank()) {
            val q = query.trim()
            list = list.filter {
                it.action.contains(q, ignoreCase = true) ||
                    it.targetType.contains(q, ignoreCase = true) ||
                    it.actorName.contains(q, ignoreCase = true) ||
                    it.details.contains(q, ignoreCase = true)
            }
        }
        return Result.success(list)
    }

    override suspend fun generateReportData(request: ReportExportRequest): Result<ReportDataPayload> {
        if (returnError) return Result.failure(Exception("Test error"))
        return Result.success(
            ReportDataPayload(
                title = "Test ${request.reportType.displayName}",
                generatedAt = "2026-03-26 12:00",
                departmentName = request.departmentName ?: "ICT",
                academicPeriodName = request.academicPeriodName ?: "Spring 2026",
                filtersDescription = "Filters: None",
                headers = listOf("Col 1", "Col 2"),
                rows = listOf(listOf("Val 1", "Val 2"), listOf("Val 3", "Val 4")),
                summaryNotes = listOf("Test summary note")
            )
        )
    }

    override fun observeAnalyticsRealtime(): Flow<String> = _events.asSharedFlow()

    fun emitEvent(event: String) {
        _events.tryEmit(event)
    }
}
