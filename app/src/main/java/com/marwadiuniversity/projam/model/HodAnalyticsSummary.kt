package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HodAnalyticsSummary(
    @SerialName("total_students")
    val totalStudents: Int = 0,
    @SerialName("total_faculty")
    val totalFaculty: Int = 0,
    @SerialName("active_teams")
    val activeTeams: Int = 0,
    @SerialName("active_projects")
    val activeProjects: Int = 0,
    @SerialName("projects_without_guide")
    val projectsWithoutGuide: Int = 0,
    @SerialName("projects_with_guide")
    val projectsWithGuide: Int = 0,
    @SerialName("completed_projects")
    val completedProjects: Int = 0,
    @SerialName("pending_guide_requests")
    val pendingGuideRequests: Int = 0,
    @SerialName("active_review_rounds")
    val activeReviewRounds: Int = 0,
    @SerialName("completed_review_rounds")
    val completedReviewRounds: Int = 0,
    @SerialName("pending_evaluations")
    val pendingEvaluations: Int = 0,
    @SerialName("published_results")
    val publishedResults: Int = 0,
    @SerialName("pending_deliverable_submissions")
    val pendingDeliverableSubmissions: Int = 0,
    @SerialName("overdue_submissions")
    val overdueSubmissions: Int = 0,
    @SerialName("department_name")
    val departmentName: String? = null,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null
)
