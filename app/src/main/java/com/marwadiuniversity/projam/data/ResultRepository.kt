package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.EvaluationMonitoringResponse
import com.marwadiuniversity.projam.model.HodResultDashboardStats
import com.marwadiuniversity.projam.model.HodResultRoundItem
import com.marwadiuniversity.projam.model.StudentPublishedResultDetail
import com.marwadiuniversity.projam.model.StudentPublishedResultItem
import com.marwadiuniversity.projam.model.StudentVerificationDetail
import com.marwadiuniversity.projam.model.StudentVerificationItem
import kotlinx.coroutines.flow.Flow

interface ResultRepository {

    suspend fun getHodResultDashboardStats(
        departmentId: String? = null
    ): Result<HodResultDashboardStats>

    suspend fun getHodResultRounds(
        departmentId: String? = null,
        periodId: String? = null,
        statusFilter: String? = null,
        searchQuery: String? = null
    ): Result<List<HodResultRoundItem>>

    suspend fun getRoundEvaluationMonitoring(
        roundId: String
    ): Result<EvaluationMonitoringResponse>

    suspend fun getRoundStudentResultsForVerification(
        roundId: String,
        searchQuery: String? = null
    ): Result<List<StudentVerificationItem>>

    suspend fun getStudentResultVerificationDetail(
        roundId: String,
        studentId: String
    ): Result<StudentVerificationDetail>

    suspend fun finalizeReviewRoundResults(
        roundId: String,
        hodId: String? = null
    ): Result<Map<String, Any?>>

    suspend fun publishReviewRoundResults(
        roundId: String,
        hodId: String? = null
    ): Result<Map<String, Any?>>

    suspend fun getStudentPublishedResults(
        studentId: String? = null
    ): Result<List<StudentPublishedResultItem>>

    suspend fun getStudentPublishedResultDetail(
        snapshotId: String
    ): Result<StudentPublishedResultDetail>

    fun observeResultUpdates(): Flow<String>
}
