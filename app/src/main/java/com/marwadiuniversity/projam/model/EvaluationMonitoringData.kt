package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvaluationOverallProgress(
    @SerialName("total_teams")
    val totalTeams: Int = 0,
    @SerialName("total_students")
    val totalStudents: Int = 0,
    @SerialName("expected_evaluations")
    val expectedEvaluations: Int = 0,
    @SerialName("submitted_evaluations")
    val submittedEvaluations: Int = 0,
    @SerialName("draft_evaluations")
    val draftEvaluations: Int = 0,
    @SerialName("missing_evaluations")
    val missingEvaluations: Int = 0,
    @SerialName("completion_percentage")
    val completionPercentage: Double = 0.0,
    @SerialName("is_ready_for_finalization")
    val isReadyForFinalization: Boolean = false
)

@Serializable
data class TeamEvaluationProgress(
    @SerialName("schedule_id")
    val scheduleId: String,
    @SerialName("team_id")
    val teamId: String,
    @SerialName("team_name")
    val teamName: String,
    @SerialName("project_title")
    val projectTitle: String? = null,
    @SerialName("leader_name")
    val leaderName: String? = null,
    @SerialName("student_count")
    val studentCount: Int = 0,
    @SerialName("panel_id")
    val panelId: String,
    @SerialName("panel_name")
    val panelName: String,
    @SerialName("assigned_reviewers")
    val assignedReviewers: List<String> = emptyList(),
    @SerialName("expected_evaluations")
    val expectedEvaluations: Int = 0,
    @SerialName("submitted_evaluations")
    val submittedEvaluations: Int = 0,
    @SerialName("pending_evaluations")
    val pendingEvaluations: Int = 0,
    val status: String = "in_progress"
) {
    val isComplete: Boolean
        get() = status.equals("completed", ignoreCase = true) || (expectedEvaluations > 0 && submittedEvaluations >= expectedEvaluations)
}

@Serializable
data class ReviewerEvaluationProgress(
    @SerialName("faculty_id")
    val facultyId: String,
    @SerialName("faculty_name")
    val facultyName: String,
    @SerialName("faculty_email")
    val facultyEmail: String? = null,
    @SerialName("assigned_teams_count")
    val assignedTeamsCount: Int = 0,
    @SerialName("expected_evaluations")
    val expectedEvaluations: Int = 0,
    @SerialName("submitted_evaluations")
    val submittedEvaluations: Int = 0,
    @SerialName("draft_evaluations")
    val draftEvaluations: Int = 0,
    @SerialName("pending_evaluations")
    val pendingEvaluations: Int = 0,
    @SerialName("progress_percentage")
    val progressPercentage: Double = 0.0
) {
    val isComplete: Boolean
        get() = expectedEvaluations > 0 && submittedEvaluations >= expectedEvaluations
}

@Serializable
data class EvaluationMonitoringResponse(
    @SerialName("review_round_id")
    val reviewRoundId: String,
    @SerialName("round_name")
    val roundName: String,
    @SerialName("result_status")
    val resultStatus: String = "in_progress",
    val overall: EvaluationOverallProgress = EvaluationOverallProgress(),
    val teams: List<TeamEvaluationProgress> = emptyList(),
    val reviewers: List<ReviewerEvaluationProgress> = emptyList()
) {
    val statusEnum: ResultStatus
        get() = ResultStatus.fromTechnicalName(resultStatus)
}
