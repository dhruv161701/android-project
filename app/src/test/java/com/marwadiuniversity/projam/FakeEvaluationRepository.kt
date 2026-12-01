package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.EvaluationRepository
import com.marwadiuniversity.projam.model.CriterionMarkInput
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.EvaluationStatus
import com.marwadiuniversity.projam.model.FacultyReviewScheduleStatus
import com.marwadiuniversity.projam.model.ReviewSessionDetails
import com.marwadiuniversity.projam.model.ReviewerDashboardStats
import com.marwadiuniversity.projam.model.ReviewerSession
import com.marwadiuniversity.projam.model.SessionEvaluationSummary
import com.marwadiuniversity.projam.model.SessionPanelFacultyMember
import com.marwadiuniversity.projam.model.SessionStudentItem
import com.marwadiuniversity.projam.model.StudentEvaluation
import com.marwadiuniversity.projam.model.StudentSummaryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.UUID

class FakeEvaluationRepository : EvaluationRepository {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override fun observeEvaluationUpdates(): Flow<String> = _events.asSharedFlow()

    var shouldFail: Boolean = false
    var failureMessage: String = "Simulated Evaluation Error"

    var scheduleStatus = FacultyReviewScheduleStatus(
        statusCode = "ACTIVE",
        statusMessage = "Review session is currently active.",
        canEnter = true,
        isActive = true,
        totalAssignedSessions = 2
    )

    override suspend fun getFacultyReviewScheduleStatus(facultyId: String?): Result<FacultyReviewScheduleStatus> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        return Result.success(scheduleStatus)
    }

    var stats = ReviewerDashboardStats(
        totalAssignedSessions = 2,
        upcomingSessions = 1,
        todaySessions = 1,
        completedEvaluations = 1,
        pendingEvaluations = 3
    )

    val sessions = mutableListOf<ReviewerSession>()
    val sessionDetailsMap = mutableMapOf<String, ReviewSessionDetails>()
    val evaluations = mutableMapOf<String, StudentEvaluation>() // key: scheduleId_studentId_reviewerId

    init {
        seedDefaults()
    }

    private fun seedDefaults() {
        val criteria = listOf(
            EvaluationCriterion(
                id = "crit_1",
                reviewRoundId = "round_1",
                name = "Problem Understanding & Architecture",
                maxMarks = 25.0,
                displayOrder = 1
            ),
            EvaluationCriterion(
                id = "crit_2",
                reviewRoundId = "round_1",
                name = "Code Quality & Implementation",
                maxMarks = 45.0,
                displayOrder = 2
            ),
            EvaluationCriterion(
                id = "crit_3",
                reviewRoundId = "round_1",
                name = "Presentation & Viva",
                maxMarks = 30.0,
                displayOrder = 3
            )
        )

        val students = listOf(
            SessionStudentItem(
                studentId = "stu_1",
                studentName = "Alice Johnson",
                studentEmail = "alice@marwadi.ac.in",
                isLeader = true,
                evaluationStatus = "submitted",
                totalObtainedMarks = 85.0,
                maxPossibleMarks = 100.0,
                submittedAt = "2025-03-25T10:10:00Z"
            ),
            SessionStudentItem(
                studentId = "stu_2",
                studentName = "Bob Smith",
                studentEmail = "bob@marwadi.ac.in",
                isLeader = false,
                evaluationStatus = "draft",
                totalObtainedMarks = 60.0,
                maxPossibleMarks = 100.0
            ),
            SessionStudentItem(
                studentId = "stu_3",
                studentName = "Charlie Brown",
                studentEmail = "charlie@marwadi.ac.in",
                isLeader = false,
                evaluationStatus = "not_started",
                totalObtainedMarks = 0.0,
                maxPossibleMarks = 100.0
            )
        )

        val panelFaculty = listOf(
            SessionPanelFacultyMember("fac_chair_1", "Dr. Rajesh Sharma", "chair", false),
            SessionPanelFacultyMember("fac_reviewer_1", "Prof. Priya Patel", "member", true),
            SessionPanelFacultyMember("fac_reviewer_2", "Prof. Ankit Mehta", "member", false)
        )

        sessionDetailsMap["sched_1"] = ReviewSessionDetails(
            scheduleId = "sched_1",
            reviewRoundId = "round_1",
            reviewName = "Preliminary Review",
            reviewNumber = 1,
            scheduledDate = "2025-03-25",
            startTime = "09:30:00",
            endTime = "10:15:00",
            location = "Lab 402",
            sessionStatus = "scheduled",
            roundStatus = "published",
            teamId = "team_alpha",
            teamName = "Alpha Developers",
            projectTitle = "Campus Shuttle Tracking",
            guideId = "fac_guide_ext",
            guideName = "Dr. Suresh Verma",
            panelId = "panel_1",
            panelName = "AI & ML Panel",
            panelFaculty = panelFaculty,
            criteria = criteria,
            students = students
        )

        sessions.add(
            ReviewerSession(
                scheduleId = "sched_1",
                reviewRoundId = "round_1",
                reviewName = "Preliminary Review",
                reviewNumber = 1,
                departmentName = "Computer Engineering",
                academicPeriodName = "Sem 7",
                scheduledDate = "2025-03-25",
                startTime = "09:30:00",
                endTime = "10:15:00",
                location = "Lab 402",
                status = "scheduled",
                teamId = "team_alpha",
                teamName = "Alpha Developers",
                projectTitle = "Campus Shuttle Tracking",
                panelId = "panel_1",
                panelName = "AI & ML Panel",
                fellowReviewersCount = 2,
                totalStudentsCount = 3,
                submittedEvaluationsCount = 1,
                draftEvaluationsCount = 1
            )
        )

        sessions.add(
            ReviewerSession(
                scheduleId = "sched_2",
                reviewRoundId = "round_1",
                reviewName = "Preliminary Review",
                reviewNumber = 1,
                departmentName = "Computer Engineering",
                academicPeriodName = "Sem 7",
                scheduledDate = "2025-03-25",
                startTime = "10:30:00",
                endTime = "11:15:00",
                location = "Lab 402",
                status = "scheduled",
                teamId = "team_beta",
                teamName = "Beta Coders",
                projectTitle = "Disaster Recovery Framework",
                panelId = "panel_1",
                panelName = "AI & ML Panel",
                fellowReviewersCount = 2,
                totalStudentsCount = 2,
                submittedEvaluationsCount = 2,
                draftEvaluationsCount = 0
            )
        )
    }

    override suspend fun getReviewerDashboardStats(facultyId: String?): Result<ReviewerDashboardStats> {
        if (shouldFail) return Result.failure(IllegalStateException(failureMessage))
        return Result.success(stats)
    }

    override suspend fun getReviewerSessions(
        facultyId: String?,
        status: String?,
        query: String?
    ): Result<List<ReviewerSession>> {
        if (shouldFail) return Result.failure(IllegalStateException(failureMessage))
        val filtered = sessions.filter { session ->
            (status.isNullOrBlank() || status == "all" || session.status.equals(status, ignoreCase = true)) &&
            (query.isNullOrBlank() ||
                    session.teamName.contains(query, ignoreCase = true) ||
                    (session.projectTitle?.contains(query, ignoreCase = true) == true) ||
                    session.reviewName.contains(query, ignoreCase = true))
        }
        return Result.success(filtered)
    }

    override suspend fun getReviewSessionDetails(
        scheduleId: String,
        facultyId: String?
    ): Result<ReviewSessionDetails> {
        if (shouldFail) return Result.failure(IllegalStateException(failureMessage))
        val details = sessionDetailsMap[scheduleId] ?: return Result.failure(IllegalArgumentException("Session not found"))

        val isGuide = !facultyId.isNullOrBlank() && details.guideId == facultyId
        if (isGuide) {
            val observerStudents = details.students.map {
                it.copy(evaluationStatus = "observer")
            }
            return Result.success(details.copy(isGuide = true, canEvaluate = false, students = observerStudents))
        }

        return Result.success(details)
    }

    override suspend fun saveStudentEvaluationDraft(
        scheduleId: String,
        studentId: String,
        marks: List<CriterionMarkInput>,
        comments: String?
    ): Result<StudentEvaluation> {
        if (shouldFail) return Result.failure(IllegalStateException(failureMessage))
        val details = sessionDetailsMap[scheduleId] ?: return Result.failure(IllegalArgumentException("Session not found"))

        // Check if student was already submitted (immutability)
        val key = "${scheduleId}_${studentId}_reviewer"
        val existing = evaluations[key]
        if (existing != null && existing.isSubmitted) {
            return Result.failure(IllegalStateException("Immutable: A submitted evaluation cannot be modified or reverted to draft."))
        }

        // Validate bounds
        val criteriaMap = details.criteria.associateBy { it.id }
        marks.forEach { mark ->
            val crit = criteriaMap[mark.criterionId]
            if (crit != null) {
                if (mark.marksObtained < 0) return Result.failure(IllegalArgumentException("Marks cannot be negative."))
                if (mark.marksObtained > crit.maxMarks) return Result.failure(IllegalArgumentException("Marks exceed criterion maximum (${crit.maxMarks})."))
            }
        }

        val totalObtained = marks.sumOf { it.marksObtained }
        val eval = StudentEvaluation(
            id = "eval_draft_" + UUID.randomUUID().toString().take(6),
            reviewRoundId = details.reviewRoundId,
            scheduleId = scheduleId,
            teamId = details.teamId,
            studentId = studentId,
            reviewerId = "reviewer_1",
            status = "draft",
            totalObtainedMarks = totalObtained,
            maxPossibleMarks = details.totalMaxMarks,
            comments = comments,
            marks = marks
        )
        evaluations[key] = eval

        // Update student list in sessionDetails
        updateSessionStudentStatus(scheduleId, studentId, "draft", totalObtained, null)
        _events.tryEmit("draft_saved_$studentId")
        return Result.success(eval)
    }

    override suspend fun submitStudentEvaluation(
        scheduleId: String,
        studentId: String,
        marks: List<CriterionMarkInput>,
        comments: String?
    ): Result<StudentEvaluation> {
        if (shouldFail) return Result.failure(IllegalStateException(failureMessage))
        val details = sessionDetailsMap[scheduleId] ?: return Result.failure(IllegalArgumentException("Session not found"))

        val key = "${scheduleId}_${studentId}_reviewer"
        val existing = evaluations[key]
        if (existing != null && existing.isSubmitted) {
            return Result.failure(IllegalStateException("Immutable: This evaluation has already been submitted and cannot be resubmitted."))
        }

        // All criteria must have marks assigned
        if (marks.size < details.criteria.size) {
            return Result.failure(IllegalArgumentException("Incomplete Evaluation: All ${details.criteria.size} criteria must have marks before submission."))
        }

        val criteriaMap = details.criteria.associateBy { it.id }
        marks.forEach { mark ->
            val crit = criteriaMap[mark.criterionId]
                ?: return Result.failure(IllegalArgumentException("Invalid criterion: ${mark.criterionId}"))
            if (mark.marksObtained < 0) return Result.failure(IllegalArgumentException("Marks cannot be negative."))
            if (mark.marksObtained > crit.maxMarks) return Result.failure(IllegalArgumentException("Marks exceed criterion maximum (${crit.maxMarks})."))
        }

        val totalObtained = marks.sumOf { it.marksObtained }
        val nowStr = "2025-03-25T11:00:00Z"
        val eval = StudentEvaluation(
            id = "eval_sub_" + UUID.randomUUID().toString().take(6),
            reviewRoundId = details.reviewRoundId,
            scheduleId = scheduleId,
            teamId = details.teamId,
            studentId = studentId,
            reviewerId = "reviewer_1",
            status = "submitted",
            totalObtainedMarks = totalObtained,
            maxPossibleMarks = details.totalMaxMarks,
            comments = comments,
            submittedAt = nowStr,
            marks = marks
        )
        evaluations[key] = eval

        updateSessionStudentStatus(scheduleId, studentId, "submitted", totalObtained, nowStr)
        _events.tryEmit("evaluation_submitted_$studentId")
        return Result.success(eval)
    }

    private fun updateSessionStudentStatus(
        scheduleId: String,
        studentId: String,
        status: String,
        totalObtained: Double,
        submittedAt: String?
    ) {
        val details = sessionDetailsMap[scheduleId] ?: return
        val updatedStudents = details.students.map { s ->
            if (s.studentId == studentId) {
                s.copy(
                    evaluationStatus = status,
                    totalObtainedMarks = totalObtained,
                    submittedAt = submittedAt ?: s.submittedAt
                )
            } else s
        }
        sessionDetailsMap[scheduleId] = details.copy(students = updatedStudents)
    }

    override suspend fun getSessionEvaluationSummary(
        scheduleId: String,
        facultyId: String?
    ): Result<SessionEvaluationSummary> {
        if (shouldFail) return Result.failure(IllegalStateException(failureMessage))
        val details = sessionDetailsMap[scheduleId] ?: return Result.failure(IllegalArgumentException("Session not found"))

        val students = details.students
        val submitted = students.count { it.status == EvaluationStatus.SUBMITTED }
        val draft = students.count { it.status == EvaluationStatus.DRAFT }
        val awaiting = students.count { it.status == EvaluationStatus.NOT_STARTED }

        val summaryItems = students.map { s ->
            StudentSummaryItem(
                studentId = s.studentId,
                studentName = s.studentName,
                studentEmail = s.studentEmail,
                status = s.evaluationStatus,
                totalObtainedMarks = if (s.status != EvaluationStatus.NOT_STARTED) s.totalObtainedMarks else null,
                maxPossibleMarks = s.maxPossibleMarks,
                submittedAt = s.submittedAt
            )
        }

        return Result.success(
            SessionEvaluationSummary(
                scheduleId = scheduleId,
                totalStudentsAssigned = students.size,
                studentsSubmitted = submitted,
                studentsDraft = draft,
                studentsAwaiting = awaiting,
                students = summaryItems
            )
        )
    }
}
