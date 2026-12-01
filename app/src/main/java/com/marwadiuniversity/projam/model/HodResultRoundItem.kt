package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HodResultRoundItem(
    val id: String,
    val name: String,
    @SerialName("review_number")
    val reviewNumber: Int = 1,
    @SerialName("department_id")
    val departmentId: String? = null,
    @SerialName("department_name")
    val departmentName: String? = null,
    @SerialName("academic_period_id")
    val academicPeriodId: String? = null,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null,
    @SerialName("start_date")
    val startDate: String? = null,
    @SerialName("end_date")
    val endDate: String? = null,
    val status: String = "published",
    @SerialName("result_status")
    val resultStatus: String = "in_progress",
    @SerialName("results_finalized_at")
    val resultsFinalizedAt: String? = null,
    @SerialName("results_published_at")
    val resultsPublishedAt: String? = null,
    @SerialName("total_assigned_teams")
    val totalAssignedTeams: Int = 0,
    @SerialName("total_assigned_students")
    val totalAssignedStudents: Int = 0,
    @SerialName("expected_evaluations")
    val expectedEvaluations: Int = 0,
    @SerialName("submitted_evaluations")
    val submittedEvaluations: Int = 0,
    @SerialName("pending_evaluations")
    val pendingEvaluations: Int = 0
) {
    val statusEnum: ResultStatus
        get() = ResultStatus.fromTechnicalName(resultStatus)

    val isReadyForVerification: Boolean
        get() = expectedEvaluations > 0 && submittedEvaluations >= expectedEvaluations

    val isFinalized: Boolean
        get() = statusEnum == ResultStatus.FINALIZED || statusEnum == ResultStatus.PUBLISHED

    val isPublished: Boolean
        get() = statusEnum == ResultStatus.PUBLISHED

    val completionPercentage: Int
        get() = if (expectedEvaluations > 0) {
            ((submittedEvaluations.toDouble() / expectedEvaluations.toDouble()) * 100).toInt()
        } else 0
}
