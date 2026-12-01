package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.EligibleReviewTeam
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.PanelFacultyMember
import com.marwadiuniversity.projam.model.ReviewDashboardStats
import com.marwadiuniversity.projam.model.ReviewPanel
import com.marwadiuniversity.projam.model.ReviewRound
import com.marwadiuniversity.projam.model.ReviewRoundValidation
import com.marwadiuniversity.projam.model.ReviewTeamSchedule
import kotlinx.coroutines.flow.Flow

interface ReviewRepository {

    suspend fun getReviewDashboardStats(
        departmentId: String? = null,
        academicPeriodId: String? = null
    ): Result<ReviewDashboardStats>

    suspend fun getReviewRounds(
        departmentId: String? = null,
        academicPeriodId: String? = null,
        status: String? = null,
        query: String? = null
    ): Result<List<ReviewRound>>

    suspend fun upsertReviewRound(
        id: String? = null,
        departmentId: String? = null,
        academicPeriodId: String? = null,
        name: String,
        description: String? = null,
        reviewNumber: Int,
        startDate: String,
        endDate: String
    ): Result<ReviewRound>

    suspend fun cancelReviewRound(
        reviewRoundId: String,
        reason: String? = null
    ): Result<Boolean>

    suspend fun getEvaluationCriteria(
        reviewRoundId: String
    ): Result<List<EvaluationCriterion>>

    suspend fun upsertEvaluationCriterion(
        id: String? = null,
        reviewRoundId: String,
        name: String,
        description: String? = null,
        maxMarks: Double,
        displayOrder: Int = 1
    ): Result<EvaluationCriterion>

    suspend fun deleteEvaluationCriterion(
        id: String,
        reviewRoundId: String
    ): Result<Boolean>

    suspend fun reorderEvaluationCriteria(
        reviewRoundId: String,
        orderedCriterionIds: List<String>
    ): Result<List<EvaluationCriterion>>

    suspend fun getEligibleTeamsForReview(
        reviewRoundId: String,
        query: String? = null
    ): Result<List<EligibleReviewTeam>>

    suspend fun getReviewTeamSchedules(
        reviewRoundId: String
    ): Result<List<ReviewTeamSchedule>>

    suspend fun scheduleReviewTeam(
        id: String? = null,
        reviewRoundId: String,
        teamId: String,
        panelId: String? = null,
        scheduledDate: String,
        startTime: String,
        endTime: String,
        location: String
    ): Result<ReviewTeamSchedule>

    suspend fun removeTeamFromReview(
        reviewRoundId: String,
        teamId: String
    ): Result<Boolean>

    suspend fun getReviewPanels(
        reviewRoundId: String
    ): Result<List<ReviewPanel>>

    suspend fun upsertReviewPanel(
        id: String? = null,
        reviewRoundId: String,
        name: String,
        description: String? = null
    ): Result<ReviewPanel>

    suspend fun deleteReviewPanel(
        panelId: String
    ): Result<Boolean>

    suspend fun assignFacultyToPanel(
        panelId: String,
        facultyId: String,
        role: String = "reviewer"
    ): Result<PanelFacultyMember>

    suspend fun removeFacultyFromPanel(
        panelId: String,
        facultyId: String
    ): Result<Boolean>

    suspend fun validateReviewRound(
        reviewRoundId: String
    ): Result<ReviewRoundValidation>

    suspend fun publishReviewRound(
        reviewRoundId: String
    ): Result<ReviewRound>

    fun observeReviewRealtime(): Flow<String>
}
