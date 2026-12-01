package com.marwadiuniversity.projam.model

enum class ReportType(
    val code: String,
    val displayName: String,
    val description: String,
    val defaultFilename: String
) {
    STUDENT_DIRECTORY(
        code = "student_directory",
        displayName = "Student Directory Report",
        description = "Complete roster of enrolled students, team affiliations, and academic standing.",
        defaultFilename = "projam_student_directory"
    ),
    FACULTY_DIRECTORY(
        code = "faculty_directory",
        displayName = "Faculty Directory Report",
        description = "Faculty members, designations, departments, guide eligibility, and workload limits.",
        defaultFilename = "projam_faculty_directory"
    ),
    TEAM_AND_PROJECT(
        code = "team_project",
        displayName = "Team & Project Report",
        description = "Registered student teams, approved capstone projects, leaders, and guide details.",
        defaultFilename = "projam_teams_and_projects"
    ),
    GUIDE_ASSIGNMENT(
        code = "guide_assignment",
        displayName = "Guide Assignment Report",
        description = "Faculty mentor distribution, assigned project teams, and capacity utilization.",
        defaultFilename = "projam_guide_assignments"
    ),
    PROJECT_PROGRESS(
        code = "project_progress",
        displayName = "Project Progress Report",
        description = "Kanban task completion rates, milestone deliverables, and stalled project flags.",
        defaultFilename = "projam_project_progress"
    ),
    FACULTY_WORKLOAD(
        code = "faculty_workload",
        displayName = "Faculty Workload Report",
        description = "Mentoring load, meeting records, review panel responsibilities, and pending reviews.",
        defaultFilename = "projam_faculty_workload"
    ),
    REVIEW_ROUND(
        code = "review_round",
        displayName = "Review Round Report",
        description = "Evaluation rounds, scheduled team presentations, review panels, and rubrics.",
        defaultFilename = "projam_review_rounds"
    ),
    EVALUATION_COMPLETION(
        code = "evaluation_completion",
        displayName = "Evaluation Completion Report",
        description = "Reviewer submission progress, pending student evaluations, and completion timelines.",
        defaultFilename = "projam_evaluation_completion"
    ),
    PUBLISHED_RESULTS(
        code = "published_results",
        displayName = "Published Results Report",
        description = "Final verified student scores, grade breakdowns, publish timestamps, and statistics.",
        defaultFilename = "projam_published_results"
    ),
    DELIVERABLE_SUBMISSION(
        code = "deliverable_submission",
        displayName = "Deliverable Submission Report",
        description = "Official project submissions, document versions, acceptance rates, and overdue flags.",
        defaultFilename = "projam_deliverable_submissions"
    ),
    AUDIT_ACTIVITY(
        code = "audit_activity",
        displayName = "Audit Activity Report",
        description = "Comprehensive audit trail of department administrative and academic events.",
        defaultFilename = "projam_audit_activity"
    );

    companion object {
        fun fromCode(code: String?): ReportType {
            return entries.find { it.code.equals(code, ignoreCase = true) } ?: STUDENT_DIRECTORY
        }
    }
}
