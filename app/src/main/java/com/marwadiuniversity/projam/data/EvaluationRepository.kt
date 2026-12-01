package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.CriterionMarkInput
import com.marwadiuniversity.projam.model.FacultyReviewScheduleStatus
import com.marwadiuniversity.projam.model.ReviewSessionDetails
import com.marwadiuniversity.projam.model.ReviewerDashboardStats
import com.marwadiuniversity.projam.model.ReviewerSession
import com.marwadiuniversity.projam.model.SessionEvaluationSummary
import com.marwadiuniversity.projam.model.StudentEvaluation
import kotlinx.coroutines.flow.Flow

interface EvaluationRepository {

    suspend fun getFacultyReviewScheduleStatus(
        facultyId: String? = null
    ): Result<FacultyReviewScheduleStatus>

    suspend fun getReviewerDashboardStats(
        facultyId: String? = null
    ): Result<ReviewerDashboardStats>

    suspend fun getReviewerSessions(
        facultyId: String? = null,
        status: String? = null,
        query: String? = null
    ): Result<List<ReviewerSession>>

    suspend fun getReviewSessionDetails(
        scheduleId: String,
        facultyId: String? = null
    ): Result<ReviewSessionDetails>

    suspend fun saveStudentEvaluationDraft(
        scheduleId: String,
        studentId: String,
        marks: List<CriterionMarkInput>,
        comments: String? = null
    ): Result<StudentEvaluation>

    suspend fun submitStudentEvaluation(
        scheduleId: String,
        studentId: String,
        marks: List<CriterionMarkInput>,
        comments: String? = null
    ): Result<StudentEvaluation>

    suspend fun getSessionEvaluationSummary(
        scheduleId: String,
        facultyId: String? = null
    ): Result<SessionEvaluationSummary>

    fun observeEvaluationUpdates(): Flow<String>
}
