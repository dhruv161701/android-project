package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.ResultRepository
import com.marwadiuniversity.projam.model.CriterionAverageItem
import com.marwadiuniversity.projam.model.EvaluationMonitoringResponse
import com.marwadiuniversity.projam.model.EvaluationOverallProgress
import com.marwadiuniversity.projam.model.HodResultDashboardStats
import com.marwadiuniversity.projam.model.HodResultRoundItem
import com.marwadiuniversity.projam.model.ResultStatus
import com.marwadiuniversity.projam.model.ReviewerCriterionMark
import com.marwadiuniversity.projam.model.ReviewerEvaluationProgress
import com.marwadiuniversity.projam.model.ReviewerSubmissionItem
import com.marwadiuniversity.projam.model.StudentPublishedCriterion
import com.marwadiuniversity.projam.model.StudentPublishedResultDetail
import com.marwadiuniversity.projam.model.StudentPublishedResultItem
import com.marwadiuniversity.projam.model.StudentVerificationDetail
import com.marwadiuniversity.projam.model.StudentVerificationItem
import com.marwadiuniversity.projam.model.TeamEvaluationProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class FakeResultRepository : ResultRepository {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override fun observeResultUpdates(): Flow<String> = _events.asSharedFlow()

    var shouldFail: Boolean = false
    var failureMessage: String = "Simulated Result Error"

    var stats = HodResultDashboardStats(
        totalReviewRounds = 4,
        awaitingEvaluation = 1,
        readyForVerification = 1,
        awaitingPublication = 1,
        publishedReviews = 1,
        totalStudentsWithPublishedResults = 24
    )

    val rounds = mutableListOf<HodResultRoundItem>()
    val monitoringMap = mutableMapOf<String, EvaluationMonitoringResponse>()
    val verificationMap = mutableMapOf<String, MutableList<StudentVerificationItem>>()
    val detailMap = mutableMapOf<String, StudentVerificationDetail>() // key: roundId_studentId
    val studentPublishedMap = mutableMapOf<String, MutableList<StudentPublishedResultItem>>()
    val publishedDetailMap = mutableMapOf<String, StudentPublishedResultDetail>()

    init {
        seedDefaults()
    }

    private fun seedDefaults() {
        val r1 = HodResultRoundItem(
            id = "round_1",
            name = "Review Round 1 - Architecture & Scope",
            reviewNumber = 1,
            departmentId = "dept_ict",
            departmentName = "Faculty of Technology (ICT)",
            academicPeriodId = "period_2025_sem6",
            academicPeriodName = "B.Tech Sem 6 (2025-2026)",
            startDate = "2026-03-01",
            endDate = "2026-03-05",
            status = "completed",
            resultStatus = "published",
            resultsFinalizedAt = "2026-03-06T14:00:00Z",
            resultsPublishedAt = "2026-03-07T10:00:00Z",
            totalAssignedTeams = 6,
            totalAssignedStudents = 18,
            expectedEvaluations = 36,
            submittedEvaluations = 36,
            pendingEvaluations = 0
        )

        val r2 = HodResultRoundItem(
            id = "round_2",
            name = "Review Round 2 - Mid-Term Code Demo",
            reviewNumber = 2,
            departmentId = "dept_ict",
            departmentName = "Faculty of Technology (ICT)",
            academicPeriodId = "period_2025_sem6",
            academicPeriodName = "B.Tech Sem 6 (2025-2026)",
            startDate = "2026-03-15",
            endDate = "2026-03-18",
            status = "completed",
            resultStatus = "finalized",
            resultsFinalizedAt = "2026-03-18T16:00:00Z",
            resultsPublishedAt = null,
            totalAssignedTeams = 6,
            totalAssignedStudents = 18,
            expectedEvaluations = 36,
            submittedEvaluations = 36,
            pendingEvaluations = 0
        )

        val r3 = HodResultRoundItem(
            id = "round_3",
            name = "Review Round 3 - Final Viva",
            reviewNumber = 3,
            departmentId = "dept_ict",
            departmentName = "Faculty of Technology (ICT)",
            academicPeriodId = "period_2025_sem6",
            academicPeriodName = "B.Tech Sem 6 (2025-2026)",
            startDate = "2026-03-25",
            endDate = "2026-03-28",
            status = "in_progress",
            resultStatus = "ready_for_verification",
            resultsFinalizedAt = null,
            resultsPublishedAt = null,
            totalAssignedTeams = 6,
            totalAssignedStudents = 18,
            expectedEvaluations = 36,
            submittedEvaluations = 36,
            pendingEvaluations = 0
        )

        val r4 = HodResultRoundItem(
            id = "round_4",
            name = "Review Round 4 - Makeup Viva",
            reviewNumber = 4,
            departmentId = "dept_ict",
            departmentName = "Faculty of Technology (ICT)",
            academicPeriodId = "period_2025_sem6",
            academicPeriodName = "B.Tech Sem 6 (2025-2026)",
            startDate = "2026-04-05",
            endDate = "2026-04-07",
            status = "scheduled",
            resultStatus = "in_progress",
            resultsFinalizedAt = null,
            resultsPublishedAt = null,
            totalAssignedTeams = 4,
            totalAssignedStudents = 12,
            expectedEvaluations = 24,
            submittedEvaluations = 8,
            pendingEvaluations = 16
        )

        rounds.addAll(listOf(r1, r2, r3, r4))

        // Monitoring for round_3
        monitoringMap["round_3"] = EvaluationMonitoringResponse(
            reviewRoundId = "round_3",
            roundName = "Review Round 3 - Final Viva",
            resultStatus = "ready_for_verification",
            overall = EvaluationOverallProgress(
                totalTeams = 6,
                totalStudents = 18,
                expectedEvaluations = 36,
                submittedEvaluations = 36,
                draftEvaluations = 0,
                missingEvaluations = 0,
                completionPercentage = 100.0,
                isReadyForFinalization = true
            ),
            teams = listOf(
                TeamEvaluationProgress(
                    scheduleId = "sched_1",
                    teamId = "team_alpha",
                    teamName = "Alpha Developers",
                    projectTitle = "Campus AI Assistant",
                    leaderName = "Aarav Sharma",
                    studentCount = 3,
                    panelId = "panel_1",
                    panelName = "Panel 1 - Artificial Intelligence",
                    assignedReviewers = listOf("Dr. Rajesh Patel", "Prof. Sneha Desai"),
                    expectedEvaluations = 6,
                    submittedEvaluations = 6,
                    pendingEvaluations = 0,
                    status = "completed"
                ),
                TeamEvaluationProgress(
                    scheduleId = "sched_2",
                    teamId = "team_beta",
                    teamName = "Beta Coders",
                    projectTitle = "IoT Smart Parking",
                    leaderName = "Rohan Verma",
                    studentCount = 3,
                    panelId = "panel_2",
                    panelName = "Panel 2 - IoT",
                    assignedReviewers = listOf("Dr. Amit Trivedi", "Prof. Sneha Desai"),
                    expectedEvaluations = 6,
                    submittedEvaluations = 6,
                    pendingEvaluations = 0,
                    status = "completed"
                )
            ),
            reviewers = listOf(
                ReviewerEvaluationProgress(
                    facultyId = "fac_patel",
                    facultyName = "Dr. Rajesh Patel",
                    facultyEmail = "rajesh.patel@marwadieducation.edu.in",
                    assignedTeamsCount = 3,
                    expectedEvaluations = 9,
                    submittedEvaluations = 9,
                    draftEvaluations = 0,
                    pendingEvaluations = 0,
                    progressPercentage = 100.0
                ),
                ReviewerEvaluationProgress(
                    facultyId = "fac_desai",
                    facultyName = "Prof. Sneha Desai",
                    facultyEmail = "sneha.desai@marwadieducation.edu.in",
                    assignedTeamsCount = 3,
                    expectedEvaluations = 9,
                    submittedEvaluations = 9,
                    draftEvaluations = 0,
                    pendingEvaluations = 0,
                    progressPercentage = 100.0
                )
            )
        )

        // Verifications for round_3
        verificationMap["round_3"] = mutableListOf(
            StudentVerificationItem(
                studentId = "stu_aarav",
                studentName = "Aarav Sharma",
                studentEmail = "aarav.sharma@marwadiuniversity.ac.in",
                teamId = "team_alpha",
                teamName = "Alpha Developers",
                projectTitle = "Campus AI Assistant",
                isLeader = true,
                expectedReviewersCount = 2,
                submittedEvaluationsCount = 2,
                calculatedAverageScore = 90.0,
                maxPossibleMarks = 100.0,
                percentage = 90.0,
                hasScoreDiscrepancy = false,
                scoreSpread = 4.0,
                status = "verified"
            ),
            StudentVerificationItem(
                studentId = "stu_diya",
                studentName = "Diya Mehta",
                studentEmail = "diya.mehta@marwadiuniversity.ac.in",
                teamId = "team_alpha",
                teamName = "Alpha Developers",
                projectTitle = "Campus AI Assistant",
                isLeader = false,
                expectedReviewersCount = 2,
                submittedEvaluationsCount = 2,
                calculatedAverageScore = 72.5,
                maxPossibleMarks = 100.0,
                percentage = 72.5,
                hasScoreDiscrepancy = true,
                scoreSpread = 25.0, // > 15 pts spread -> discrepancy!
                status = "discrepancy"
            )
        )

        // Detail for stu_aarav in round_3
        detailMap["round_3_stu_aarav"] = StudentVerificationDetail(
            studentId = "stu_aarav",
            studentName = "Aarav Sharma",
            studentEmail = "aarav.sharma@marwadiuniversity.ac.in",
            teamName = "Alpha Developers",
            projectTitle = "Campus AI Assistant",
            reviewRoundId = "round_3",
            roundName = "Review Round 3 - Final Viva",
            averageScore = 90.0,
            maxPossibleMarks = 100.0,
            percentage = 90.0,
            criteriaAverages = listOf(
                CriterionAverageItem("crit_1", "Problem Scope", "Clarity", 25.0, 1, 23.0),
                CriterionAverageItem("crit_2", "Architecture", "Design", 25.0, 2, 22.0),
                CriterionAverageItem("crit_3", "Code Quality", "Clean code", 25.0, 3, 23.0),
                CriterionAverageItem("crit_4", "Q&A Presentation", "Defense", 25.0, 4, 22.0)
            ),
            reviewerEvaluations = listOf(
                ReviewerSubmissionItem(
                    evaluationId = "eval_01",
                    reviewerId = "fac_patel",
                    reviewerName = "Dr. Rajesh Patel",
                    reviewerEmail = "rajesh.patel@marwadieducation.edu.in",
                    totalObtainedMarks = 92.0,
                    maxPossibleMarks = 100.0,
                    comments = "Outstanding technical execution and clear presentation.",
                    submittedAt = "2026-03-26T11:00:00Z",
                    marks = listOf(
                        ReviewerCriterionMark("crit_1", "Problem Scope", 24.0, 25.0),
                        ReviewerCriterionMark("crit_2", "Architecture", 23.0, 25.0),
                        ReviewerCriterionMark("crit_3", "Code Quality", 23.0, 25.0),
                        ReviewerCriterionMark("crit_4", "Q&A Presentation", 22.0, 25.0)
                    )
                ),
                ReviewerSubmissionItem(
                    evaluationId = "eval_02",
                    reviewerId = "fac_desai",
                    reviewerName = "Prof. Sneha Desai",
                    reviewerEmail = "sneha.desai@marwadieducation.edu.in",
                    totalObtainedMarks = 88.0,
                    maxPossibleMarks = 100.0,
                    comments = "Very good understanding of the system flow.",
                    submittedAt = "2026-03-26T11:30:00Z",
                    marks = listOf(
                        ReviewerCriterionMark("crit_1", "Problem Scope", 22.0, 25.0),
                        ReviewerCriterionMark("crit_2", "Architecture", 21.0, 25.0),
                        ReviewerCriterionMark("crit_3", "Code Quality", 23.0, 25.0),
                        ReviewerCriterionMark("crit_4", "Q&A Presentation", 22.0, 25.0)
                    )
                )
            )
        )

        // Student Published Results for stu_aarav
        studentPublishedMap["stu_aarav"] = mutableListOf(
            StudentPublishedResultItem(
                resultId = "snap_01",
                reviewRoundId = "round_1",
                reviewName = "Review Round 1 - Architecture & Scope",
                reviewNumber = 1,
                academicPeriodName = "B.Tech Sem 6 (2025-2026)",
                departmentName = "Faculty of Technology (ICT)",
                publishedAt = "2026-03-07T10:00:00Z",
                totalObtainedMarks = 92.0,
                maxPossibleMarks = 100.0,
                percentage = 92.0,
                status = "published"
            )
        )

        publishedDetailMap["snap_01"] = StudentPublishedResultDetail(
            resultId = "snap_01",
            reviewRoundId = "round_1",
            reviewName = "Review Round 1 - Architecture & Scope",
            reviewNumber = 1,
            academicPeriodName = "B.Tech Sem 6 (2025-2026)",
            publishedAt = "2026-03-07T10:00:00Z",
            totalObtainedMarks = 92.0,
            maxPossibleMarks = 100.0,
            percentage = 92.0,
            status = "published",
            criterionBreakdown = listOf(
                StudentPublishedCriterion("crit_1", "Problem Scope", "Clarity", 25.0, 23.5),
                StudentPublishedCriterion("crit_2", "Architecture", "Design", 25.0, 23.0),
                StudentPublishedCriterion("crit_3", "Code Quality", "Clean code", 25.0, 23.0),
                StudentPublishedCriterion("crit_4", "Q&A Presentation", "Defense", 25.0, 22.5)
            )
        )
    }

    override suspend fun getHodResultDashboardStats(departmentId: String?): Result<HodResultDashboardStats> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        return Result.success(stats)
    }

    override suspend fun getHodResultRounds(
        departmentId: String?,
        periodId: String?,
        statusFilter: String?,
        searchQuery: String?
    ): Result<List<HodResultRoundItem>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        var filtered = rounds.toList()
        if (!statusFilter.isNullOrBlank() && statusFilter != "ALL") {
            filtered = filtered.filter { it.resultStatus.equals(statusFilter, ignoreCase = true) }
        }
        if (!searchQuery.isNullOrBlank()) {
            filtered = filtered.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                it.departmentName?.contains(searchQuery, ignoreCase = true) == true
            }
        }
        return Result.success(filtered)
    }

    override suspend fun getRoundEvaluationMonitoring(roundId: String): Result<EvaluationMonitoringResponse> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val monitoring = monitoringMap[roundId]
            ?: return Result.failure(Exception("No monitoring found for round $roundId"))
        return Result.success(monitoring)
    }

    override suspend fun getRoundStudentResultsForVerification(
        roundId: String,
        searchQuery: String?
    ): Result<List<StudentVerificationItem>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val list = verificationMap[roundId] ?: emptyList()
        var filtered = list.toList()
        if (!searchQuery.isNullOrBlank()) {
            filtered = filtered.filter {
                it.studentName.contains(searchQuery, ignoreCase = true) ||
                it.teamName.contains(searchQuery, ignoreCase = true)
            }
        }
        return Result.success(filtered)
    }

    override suspend fun getStudentResultVerificationDetail(
        roundId: String,
        studentId: String
    ): Result<StudentVerificationDetail> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val key = "${roundId}_$studentId"
        val detail = detailMap[key]
            ?: return Result.failure(Exception("Detail not found for $key"))
        return Result.success(detail)
    }

    override suspend fun finalizeReviewRoundResults(
        roundId: String,
        hodId: String?
    ): Result<Map<String, Any?>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val index = rounds.indexOfFirst { it.id == roundId }
        if (index != -1) {
            val updated = rounds[index].copy(
                resultStatus = ResultStatus.FINALIZED.technicalName,
                resultsFinalizedAt = "2026-03-28T18:00:00Z"
            )
            rounds[index] = updated
        }
        stats = stats.copy(
            readyForVerification = (stats.readyForVerification - 1).coerceAtLeast(0),
            awaitingPublication = stats.awaitingPublication + 1
        )
        _events.tryEmit("review_round_finalized")
        return Result.success(
            mapOf(
                "success" to true,
                "status" to "finalized",
                "finalized_count" to 18,
                "round_id" to roundId
            )
        )
    }

    override suspend fun publishReviewRoundResults(
        roundId: String,
        hodId: String?
    ): Result<Map<String, Any?>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val index = rounds.indexOfFirst { it.id == roundId }
        if (index != -1) {
            val updated = rounds[index].copy(
                resultStatus = ResultStatus.PUBLISHED.technicalName,
                resultsPublishedAt = "2026-03-28T18:30:00Z"
            )
            rounds[index] = updated
        }
        stats = stats.copy(
            awaitingPublication = (stats.awaitingPublication - 1).coerceAtLeast(0),
            publishedReviews = stats.publishedReviews + 1,
            totalStudentsWithPublishedResults = stats.totalStudentsWithPublishedResults + 18
        )

        // Make newly published results available to student
        val round = rounds.find { it.id == roundId }
        if (round != null) {
            studentPublishedMap.getOrPut("stu_aarav") { mutableListOf() }.add(
                StudentPublishedResultItem(
                    resultId = "snap_new_$roundId",
                    reviewRoundId = roundId,
                    reviewName = round.name,
                    reviewNumber = round.reviewNumber,
                    academicPeriodName = round.academicPeriodName,
                    departmentName = round.departmentName,
                    publishedAt = "2026-03-28T18:30:00Z",
                    totalObtainedMarks = 90.0,
                    maxPossibleMarks = 100.0,
                    percentage = 90.0,
                    status = "published"
                )
            )
        }

        _events.tryEmit("review_round_published")
        return Result.success(
            mapOf(
                "success" to true,
                "status" to "published",
                "published_count" to 18,
                "round_id" to roundId
            )
        )
    }

    override suspend fun getStudentPublishedResults(studentId: String?): Result<List<StudentPublishedResultItem>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val target = studentId ?: "stu_aarav"
        return Result.success(studentPublishedMap[target] ?: emptyList())
    }

    override suspend fun getStudentPublishedResultDetail(snapshotId: String): Result<StudentPublishedResultDetail> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val detail = publishedDetailMap[snapshotId]
            ?: return Result.failure(Exception("Snapshot detail not found for $snapshotId"))
        return Result.success(detail)
    }
}
