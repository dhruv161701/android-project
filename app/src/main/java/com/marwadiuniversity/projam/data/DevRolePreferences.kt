package com.marwadiuniversity.projam.data

import android.content.Context
import android.content.SharedPreferences
import com.marwadiuniversity.projam.model.UserRole

/**
 * Isolated development-only storage for temporary role selection and profile confirmation.
 *
 * IMPORTANT SECURITY NOTE:
 * This is strictly a development/testing mechanism. In production, role assignment
 * will be enforced server-side based on university domains (@marwadiuniversity.ac.in
 * for students, @marwadieducation.edu.in for faculty/HOD) and verified claims.
 * Client-selected roles must NEVER bypass Row Level Security or grant privileged access.
 */
class DevRolePreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun saveRole(userId: String, role: UserRole) {
        prefs.edit()
            .putString(KEY_ROLE_PREFIX + userId, role.technicalName)
            .apply()
    }

    fun getRole(userId: String): UserRole? {
        val technicalName = prefs.getString(KEY_ROLE_PREFIX + userId, null)
        return UserRole.fromTechnicalName(technicalName)
    }

    fun setProfileConfirmed(userId: String, confirmed: Boolean) {
        prefs.edit()
            .putBoolean(KEY_CONFIRMED_PREFIX + userId, confirmed)
            .apply()
    }

    fun isProfileConfirmed(userId: String): Boolean {
        return prefs.getBoolean(KEY_CONFIRMED_PREFIX + userId, false)
    }

    fun saveDepartment(userId: String, department: String) {
        prefs.edit()
            .putString(KEY_DEPARTMENT_PREFIX + userId, department)
            .apply()
    }

    fun getDepartment(userId: String): String {
        return prefs.getString(KEY_DEPARTMENT_PREFIX + userId, "Computer Engineering") ?: "Computer Engineering"
    }

    fun clear(userId: String) {
        prefs.edit()
            .remove(KEY_ROLE_PREFIX + userId)
            .remove(KEY_CONFIRMED_PREFIX + userId)
            .remove(KEY_DEPARTMENT_PREFIX + userId)
            .remove(KEY_TEAM_PREFIX + userId)
            .remove(KEY_INVITATIONS_PREFIX + userId)
            .remove(KEY_GUIDE_REQUESTS_PREFIX + userId)
            .remove(KEY_ASSIGNED_PROJECTS_PREFIX + userId)
            .remove(KEY_FACULTY_DASHBOARD_PREFIX + userId)
            .apply()
    }

    fun saveCachedTeam(userId: String, teamJson: String) {
        prefs.edit().putString(KEY_TEAM_PREFIX + userId, teamJson).apply()
    }

    fun getCachedTeam(userId: String): String? {
        return prefs.getString(KEY_TEAM_PREFIX + userId, null)
    }

    fun getAllCachedTeams(): List<String> {
        return prefs.all.filterKeys { it.startsWith(KEY_TEAM_PREFIX) }.values.mapNotNull { it as? String }
    }

    fun clearCachedTeam(userId: String) {
        prefs.edit().remove(KEY_TEAM_PREFIX + userId).apply()
    }

    fun saveCachedInvitations(userId: String, invitationsJson: String) {
        prefs.edit().putString(KEY_INVITATIONS_PREFIX + userId, invitationsJson).apply()
    }

    fun getCachedInvitations(userId: String): String? {
        return prefs.getString(KEY_INVITATIONS_PREFIX + userId, null)
    }

    fun saveGlobalInvitations(invitationsJson: String) {
        prefs.edit().putString(KEY_GLOBAL_INVITATIONS, invitationsJson).apply()
    }

    fun getGlobalInvitations(): String? {
        return prefs.getString(KEY_GLOBAL_INVITATIONS, null)
    }

    fun saveCachedMessages(teamId: String, messagesJson: String) {
        prefs.edit().putString(KEY_MESSAGES_PREFIX + teamId, messagesJson).apply()
    }

    fun getCachedMessages(teamId: String): String? {
        return prefs.getString(KEY_MESSAGES_PREFIX + teamId, null)
    }

    fun saveLastReadTime(teamId: String, timestamp: String) {
        prefs.edit().putString(KEY_LAST_READ_PREFIX + teamId, timestamp).apply()
    }

    fun getLastReadTime(teamId: String): String? {
        return prefs.getString(KEY_LAST_READ_PREFIX + teamId, null)
    }

    fun saveCachedTasks(teamId: String, tasksJson: String) {
        prefs.edit().putString(KEY_TASKS_PREFIX + teamId, tasksJson).apply()
    }

    fun getCachedTasks(teamId: String): String? {
        return prefs.getString(KEY_TASKS_PREFIX + teamId, null)
    }

    fun clearCachedTasks(teamId: String) {
        prefs.edit().remove(KEY_TASKS_PREFIX + teamId).apply()
    }

    fun saveCachedFaculty(facultyJson: String) {
        prefs.edit().putString(KEY_FACULTY_LIST, facultyJson).apply()
    }

    fun getCachedFaculty(): String? {
        return prefs.getString(KEY_FACULTY_LIST, null)
    }

    fun saveCachedGuideRequests(userId: String, requestsJson: String) {
        prefs.edit().putString(KEY_GUIDE_REQUESTS_PREFIX + userId, requestsJson).apply()
    }

    fun getCachedGuideRequests(userId: String): String? {
        return prefs.getString(KEY_GUIDE_REQUESTS_PREFIX + userId, null)
    }

    fun saveGlobalGuideRequests(requestsJson: String) {
        prefs.edit().putString(KEY_GLOBAL_GUIDE_REQUESTS, requestsJson).apply()
    }

    fun getGlobalGuideRequests(): String? {
        return prefs.getString(KEY_GLOBAL_GUIDE_REQUESTS, null)
    }

    fun saveCachedTeamGuideStatus(teamId: String, statusJson: String) {
        prefs.edit().putString(KEY_TEAM_GUIDE_STATUS_PREFIX + teamId, statusJson).apply()
    }

    fun getCachedTeamGuideStatus(teamId: String): String? {
        return prefs.getString(KEY_TEAM_GUIDE_STATUS_PREFIX + teamId, null)
    }

    fun saveCachedFacultyDashboard(facultyId: String, json: String) {
        prefs.edit().putString(KEY_FACULTY_DASHBOARD_PREFIX + facultyId, json).apply()
    }

    fun getCachedFacultyDashboard(facultyId: String): String? {
        return prefs.getString(KEY_FACULTY_DASHBOARD_PREFIX + facultyId, null)
    }

    fun clearCachedFacultyDashboard(facultyId: String) {
        prefs.edit().remove(KEY_FACULTY_DASHBOARD_PREFIX + facultyId).apply()
    }

    fun saveCachedAssignedProjects(facultyId: String, json: String) {
        prefs.edit().putString(KEY_ASSIGNED_PROJECTS_PREFIX + facultyId, json).apply()
    }

    fun getCachedAssignedProjects(facultyId: String): String? {
        return prefs.getString(KEY_ASSIGNED_PROJECTS_PREFIX + facultyId, null)
    }

    fun saveCachedMeetingRecords(teamId: String, json: String) {
        prefs.edit().putString(KEY_MEETING_RECORDS_PREFIX + teamId, json).apply()
    }

    fun getCachedMeetingRecords(teamId: String): String? {
        return prefs.getString(KEY_MEETING_RECORDS_PREFIX + teamId, null)
    }

    fun saveCachedHodDashboard(hodId: String, json: String) {
        prefs.edit().putString(KEY_HOD_DASHBOARD_PREFIX + hodId, json).apply()
    }

    fun getCachedHodDashboard(hodId: String): String? {
        return prefs.getString(KEY_HOD_DASHBOARD_PREFIX + hodId, null)
    }

    fun saveCachedDepartments(json: String) {
        prefs.edit().putString(KEY_DEPARTMENTS, json).apply()
    }

    fun getCachedDepartments(): String? {
        return prefs.getString(KEY_DEPARTMENTS, null)
    }

    fun saveCachedAcademicPeriods(json: String) {
        prefs.edit().putString(KEY_ACADEMIC_PERIODS, json).apply()
    }

    fun getCachedAcademicPeriods(): String? {
        return prefs.getString(KEY_ACADEMIC_PERIODS, null)
    }

    fun saveCachedFacultyDirectory(json: String) {
        prefs.edit().putString(KEY_FACULTY_DIRECTORY, json).apply()
    }

    fun getCachedFacultyDirectory(): String? {
        return prefs.getString(KEY_FACULTY_DIRECTORY, null)
    }

    fun saveCachedUserDirectory(json: String) {
        prefs.edit().putString(KEY_USER_DIRECTORY, json).apply()
    }

    fun getCachedUserDirectory(): String? {
        return prefs.getString(KEY_USER_DIRECTORY, null)
    }

    fun saveReviewDashboardStats(statsJson: String) {
        prefs.edit().putString(KEY_REVIEW_STATS, statsJson).apply()
    }

    fun getCachedReviewDashboardStats(): String? {
        return prefs.getString(KEY_REVIEW_STATS, null)
    }

    fun saveReviewRounds(roundsJson: String) {
        prefs.edit().putString(KEY_REVIEW_ROUNDS, roundsJson).apply()
    }

    fun getCachedReviewRounds(): String? {
        return prefs.getString(KEY_REVIEW_ROUNDS, null)
    }

    fun saveEvaluationCriteria(reviewRoundId: String, criteriaJson: String) {
        prefs.edit().putString(KEY_EVAL_CRITERIA_PREFIX + reviewRoundId, criteriaJson).apply()
    }

    fun getCachedEvaluationCriteria(reviewRoundId: String): String? {
        return prefs.getString(KEY_EVAL_CRITERIA_PREFIX + reviewRoundId, null)
    }

    fun saveReviewPanels(reviewRoundId: String, panelsJson: String) {
        prefs.edit().putString(KEY_REVIEW_PANELS_PREFIX + reviewRoundId, panelsJson).apply()
    }

    fun getCachedReviewPanels(reviewRoundId: String): String? {
        return prefs.getString(KEY_REVIEW_PANELS_PREFIX + reviewRoundId, null)
    }

    fun saveReviewTeamSchedules(reviewRoundId: String, schedulesJson: String) {
        prefs.edit().putString(KEY_TEAM_SCHEDULES_PREFIX + reviewRoundId, schedulesJson).apply()
    }

    fun getCachedReviewTeamSchedules(reviewRoundId: String): String? {
        return prefs.getString(KEY_TEAM_SCHEDULES_PREFIX + reviewRoundId, null)
    }

    fun saveReviewerDashboardStats(facultyId: String, json: String) {
        prefs.edit().putString(KEY_REVIEWER_STATS_PREFIX + facultyId, json).apply()
    }

    fun getCachedReviewerDashboardStats(facultyId: String): String? {
        return prefs.getString(KEY_REVIEWER_STATS_PREFIX + facultyId, null)
    }

    fun saveFacultyReviewScheduleStatus(facultyId: String, json: String) {
        prefs.edit().putString(KEY_FACULTY_REVIEW_SCHEDULE_STATUS_PREFIX + facultyId, json).apply()
    }

    fun getCachedFacultyReviewScheduleStatus(facultyId: String): String? {
        return prefs.getString(KEY_FACULTY_REVIEW_SCHEDULE_STATUS_PREFIX + facultyId, null)
    }

    fun saveReviewerSessions(facultyId: String, json: String) {
        prefs.edit().putString(KEY_REVIEWER_SESSIONS_PREFIX + facultyId, json).apply()
    }

    fun getCachedReviewerSessions(facultyId: String): String? {
        return prefs.getString(KEY_REVIEWER_SESSIONS_PREFIX + facultyId, null)
    }

    fun saveReviewSessionDetails(scheduleId: String, json: String) {
        prefs.edit().putString(KEY_SESSION_DETAILS_PREFIX + scheduleId, json).apply()
    }

    fun getCachedReviewSessionDetails(scheduleId: String): String? {
        return prefs.getString(KEY_SESSION_DETAILS_PREFIX + scheduleId, null)
    }

    fun saveStudentEvaluationDraft(scheduleId: String, studentId: String, json: String) {
        prefs.edit().putString(KEY_EVAL_DRAFT_PREFIX + scheduleId + "_" + studentId, json).apply()
    }

    fun getCachedStudentEvaluationDraft(scheduleId: String, studentId: String): String? {
        return prefs.getString(KEY_EVAL_DRAFT_PREFIX + scheduleId + "_" + studentId, null)
    }

    fun saveSessionEvaluationSummary(scheduleId: String, json: String) {
        prefs.edit().putString(KEY_SESSION_SUMMARY_PREFIX + scheduleId, json).apply()
    }

    fun getCachedSessionEvaluationSummary(scheduleId: String): String? {
        return prefs.getString(KEY_SESSION_SUMMARY_PREFIX + scheduleId, null)
    }

    fun saveHodResultDashboardStats(json: String) {
        prefs.edit().putString(KEY_HOD_RESULT_STATS, json).apply()
    }

    fun getCachedHodResultDashboardStats(): String? {
        return prefs.getString(KEY_HOD_RESULT_STATS, null)
    }

    fun saveHodResultRounds(json: String) {
        prefs.edit().putString(KEY_HOD_RESULT_ROUNDS, json).apply()
    }

    fun getCachedHodResultRounds(): String? {
        return prefs.getString(KEY_HOD_RESULT_ROUNDS, null)
    }

    fun saveEvaluationMonitoring(roundId: String, json: String) {
        prefs.edit().putString(KEY_EVAL_MONITORING_PREFIX + roundId, json).apply()
    }

    fun getCachedEvaluationMonitoring(roundId: String): String? {
        return prefs.getString(KEY_EVAL_MONITORING_PREFIX + roundId, null)
    }

    fun saveStudentVerificationItems(roundId: String, json: String) {
        prefs.edit().putString(KEY_STUDENT_VERIFICATION_PREFIX + roundId, json).apply()
    }

    fun getCachedStudentVerificationItems(roundId: String): String? {
        return prefs.getString(KEY_STUDENT_VERIFICATION_PREFIX + roundId, null)
    }

    fun saveStudentVerificationDetail(roundId: String, studentId: String, json: String) {
        prefs.edit().putString(KEY_VERIFICATION_DETAIL_PREFIX + roundId + "_" + studentId, json).apply()
    }

    fun getCachedStudentVerificationDetail(roundId: String, studentId: String): String? {
        return prefs.getString(KEY_VERIFICATION_DETAIL_PREFIX + roundId + "_" + studentId, null)
    }

    fun saveStudentPublishedResults(studentId: String, json: String) {
        prefs.edit().putString(KEY_STUDENT_PUBLISHED_PREFIX + studentId, json).apply()
    }

    fun getCachedStudentPublishedResults(studentId: String): String? {
        return prefs.getString(KEY_STUDENT_PUBLISHED_PREFIX + studentId, null)
    }

    fun clearStudentPublishedResults(studentId: String) {
        prefs.edit().remove(KEY_STUDENT_PUBLISHED_PREFIX + studentId).apply()
    }

    fun clearAllPublishedResults() {
        val editor = prefs.edit()
        prefs.all.keys.filter {
            it.startsWith(KEY_STUDENT_PUBLISHED_PREFIX) ||
            it.startsWith(KEY_STUDENT_DETAIL_PREFIX) ||
            it.startsWith(KEY_STUDENT_VERIFICATION_PREFIX) ||
            it.startsWith(KEY_VERIFICATION_DETAIL_PREFIX)
        }.forEach { editor.remove(it) }
        editor.apply()
    }

    fun saveStudentPublishedResultDetail(snapshotId: String, json: String) {
        prefs.edit().putString(KEY_STUDENT_DETAIL_PREFIX + snapshotId, json).apply()
    }

    fun getCachedStudentPublishedResultDetail(snapshotId: String): String? {
        return prefs.getString(KEY_STUDENT_DETAIL_PREFIX + snapshotId, null)
    }

    fun saveCachedNotifications(userId: String, json: String) {
        prefs.edit().putString(KEY_NOTIFICATIONS_PREFIX + userId, json).apply()
    }

    fun getCachedNotifications(userId: String): String? {
        return prefs.getString(KEY_NOTIFICATIONS_PREFIX + userId, null)
    }

    fun saveCachedAnnouncements(key: String, json: String) {
        prefs.edit().putString(KEY_ANNOUNCEMENTS_PREFIX + key, json).apply()
    }

    fun getCachedAnnouncements(key: String): String? {
        return prefs.getString(KEY_ANNOUNCEMENTS_PREFIX + key, null)
    }

    fun saveCachedHodAnnouncements(deptId: String, json: String) {
        prefs.edit().putString(KEY_HOD_ANNOUNCEMENTS_PREFIX + deptId, json).apply()
    }

    fun getCachedHodAnnouncements(deptId: String): String? {
        return prefs.getString(KEY_HOD_ANNOUNCEMENTS_PREFIX + deptId, null)
    }

    fun saveCachedNotificationPreferences(userId: String, json: String) {
        prefs.edit().putString(KEY_NOTIF_PREFS_PREFIX + userId, json).apply()
    }

    fun getCachedNotificationPreferences(userId: String): String? {
        return prefs.getString(KEY_NOTIF_PREFS_PREFIX + userId, null)
    }

    fun saveProjectGithubRepo(teamId: String, json: String) {
        prefs.edit().putString(KEY_GITHUB_REPO_PREFIX + teamId, json).apply()
    }

    fun getProjectGithubRepo(teamId: String): String? {
        return prefs.getString(KEY_GITHUB_REPO_PREFIX + teamId, null)
    }

    fun removeProjectGithubRepo(teamId: String) {
        prefs.edit().remove(KEY_GITHUB_REPO_PREFIX + teamId).apply()
    }

    fun saveGithubActivity(teamId: String, json: String) {
        prefs.edit().putString(KEY_GITHUB_ACTIVITY_PREFIX + teamId, json).apply()
    }

    fun getGithubActivity(teamId: String): String? {
        return prefs.getString(KEY_GITHUB_ACTIVITY_PREFIX + teamId, null)
    }

    fun saveTeamDocuments(teamId: String, json: String) {
        prefs.edit().putString(KEY_TEAM_DOCS_PREFIX + teamId, json).apply()
    }

    fun getTeamDocuments(teamId: String): String? {
        return prefs.getString(KEY_TEAM_DOCS_PREFIX + teamId, null)
    }

    fun saveDocumentDetails(docId: String, json: String) {
        prefs.edit().putString(KEY_DOC_DETAILS_PREFIX + docId, json).apply()
    }

    fun getDocumentDetails(docId: String): String? {
        return prefs.getString(KEY_DOC_DETAILS_PREFIX + docId, null)
    }

    fun saveTeamDeliverables(teamId: String, json: String) {
        prefs.edit().putString(KEY_TEAM_DELIVERABLES_PREFIX + teamId, json).apply()
    }

    fun getTeamDeliverables(teamId: String): String? {
        return prefs.getString(KEY_TEAM_DELIVERABLES_PREFIX + teamId, null)
    }

    fun saveHodDeliverables(deptId: String, json: String) {
        prefs.edit().putString(KEY_HOD_DELIVERABLES_PREFIX + deptId, json).apply()
    }

    fun getHodDeliverables(deptId: String): String? {
        return prefs.getString(KEY_HOD_DELIVERABLES_PREFIX + deptId, null)
    }

    fun saveGuideSubmissions(facultyId: String, json: String) {
        prefs.edit().putString(KEY_GUIDE_SUBMISSIONS_PREFIX + facultyId, json).apply()
    }

    fun getGuideSubmissions(facultyId: String): String? {
        return prefs.getString(KEY_GUIDE_SUBMISSIONS_PREFIX + facultyId, null)
    }

    fun saveSubmissionHistory(submissionId: String, json: String) {
        prefs.edit().putString(KEY_SUBMISSION_HISTORY_PREFIX + submissionId, json).apply()
    }

    fun getSubmissionHistory(submissionId: String): String? {
        return prefs.getString(KEY_SUBMISSION_HISTORY_PREFIX + submissionId, null)
    }

    fun saveHodAnalyticsSummary(key: String, json: String) {
        prefs.edit().putString(KEY_HOD_ANALYTICS_SUMMARY_PREFIX + key, json).apply()
    }

    fun getHodAnalyticsSummary(key: String): String? {
        return prefs.getString(KEY_HOD_ANALYTICS_SUMMARY_PREFIX + key, null)
    }

    fun saveProjectProgressAnalytics(key: String, json: String) {
        prefs.edit().putString(KEY_PROJECT_PROGRESS_ANALYTICS_PREFIX + key, json).apply()
    }

    fun getProjectProgressAnalytics(key: String): String? {
        return prefs.getString(KEY_PROJECT_PROGRESS_ANALYTICS_PREFIX + key, null)
    }

    fun saveFacultyWorkloadAnalytics(key: String, json: String) {
        prefs.edit().putString(KEY_FACULTY_WORKLOAD_ANALYTICS_PREFIX + key, json).apply()
    }

    fun getFacultyWorkloadAnalytics(key: String): String? {
        return prefs.getString(KEY_FACULTY_WORKLOAD_ANALYTICS_PREFIX + key, null)
    }

    fun saveReviewAnalytics(key: String, json: String) {
        prefs.edit().putString(KEY_REVIEW_ANALYTICS_PREFIX + key, json).apply()
    }

    fun getReviewAnalytics(key: String): String? {
        return prefs.getString(KEY_REVIEW_ANALYTICS_PREFIX + key, null)
    }

    fun saveDeliverableAnalytics(key: String, json: String) {
        prefs.edit().putString(KEY_DELIVERABLE_ANALYTICS_PREFIX + key, json).apply()
    }

    fun getDeliverableAnalytics(key: String): String? {
        return prefs.getString(KEY_DELIVERABLE_ANALYTICS_PREFIX + key, null)
    }

    fun saveGithubAccessToken(token: String?) {
        if (token != null) {
            prefs.edit().putString(KEY_GITHUB_ACCESS_TOKEN, token).apply()
        } else {
            prefs.edit().remove(KEY_GITHUB_ACCESS_TOKEN).apply()
        }
    }

    fun getGithubAccessToken(): String? {
        return prefs.getString(KEY_GITHUB_ACCESS_TOKEN, null)
    }

    fun saveAuditLogs(json: String) {
        prefs.edit().putString(KEY_AUDIT_LOGS, json).apply()
    }

    fun getAuditLogs(): String? {
        return prefs.getString(KEY_AUDIT_LOGS, null)
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "dev_projam_auth_prefs"
        private const val KEY_ROLE_PREFIX = "role_dev_"
        private const val KEY_CONFIRMED_PREFIX = "confirmed_dev_"
        private const val KEY_TEAM_PREFIX = "team_dev_"
        private const val KEY_INVITATIONS_PREFIX = "invitations_dev_"
        private const val KEY_GLOBAL_INVITATIONS = "global_invitations_dev"
        private const val KEY_MESSAGES_PREFIX = "chat_messages_"
        private const val KEY_LAST_READ_PREFIX = "chat_last_read_"
        private const val KEY_TASKS_PREFIX = "kanban_tasks_"
        private const val KEY_FACULTY_LIST = "faculty_list_dev"
        private const val KEY_GUIDE_REQUESTS_PREFIX = "guide_requests_"
        private const val KEY_GLOBAL_GUIDE_REQUESTS = "global_guide_requests_dev"
        private const val KEY_TEAM_GUIDE_STATUS_PREFIX = "team_guide_status_"
        private const val KEY_FACULTY_DASHBOARD_PREFIX = "faculty_dashboard_"
        private const val KEY_ASSIGNED_PROJECTS_PREFIX = "assigned_projects_"
        private const val KEY_MEETING_RECORDS_PREFIX = "meeting_records_"
        private const val KEY_HOD_DASHBOARD_PREFIX = "hod_dashboard_"
        private const val KEY_DEPARTMENTS = "hod_departments"
        private const val KEY_ACADEMIC_PERIODS = "hod_academic_periods"
        private const val KEY_FACULTY_DIRECTORY = "hod_faculty_dir"
        private const val KEY_USER_DIRECTORY = "hod_user_dir"
        private const val KEY_REVIEW_STATS = "review_dashboard_stats"
        private const val KEY_REVIEW_ROUNDS = "review_rounds_cache"
        private const val KEY_EVAL_CRITERIA_PREFIX = "eval_criteria_"
        private const val KEY_REVIEW_PANELS_PREFIX = "review_panels_"
        private const val KEY_TEAM_SCHEDULES_PREFIX = "team_schedules_"
        private const val KEY_REVIEWER_STATS_PREFIX = "reviewer_stats_"
        private const val KEY_FACULTY_REVIEW_SCHEDULE_STATUS_PREFIX = "fac_rev_sched_status_"
        private const val KEY_REVIEWER_SESSIONS_PREFIX = "reviewer_sessions_"
        private const val KEY_SESSION_DETAILS_PREFIX = "session_details_"
        private const val KEY_EVAL_DRAFT_PREFIX = "eval_draft_"
        private const val KEY_SESSION_SUMMARY_PREFIX = "session_summary_"
        private const val KEY_HOD_RESULT_STATS = "hod_result_stats"
        private const val KEY_HOD_RESULT_ROUNDS = "hod_result_rounds"
        private const val KEY_EVAL_MONITORING_PREFIX = "eval_monitoring_"
        private const val KEY_STUDENT_VERIFICATION_PREFIX = "student_verification_"
        private const val KEY_VERIFICATION_DETAIL_PREFIX = "verification_detail_"
        private const val KEY_STUDENT_PUBLISHED_PREFIX = "student_published_"
        private const val KEY_STUDENT_DETAIL_PREFIX = "student_detail_"
        private const val KEY_NOTIFICATIONS_PREFIX = "notifications_"
        private const val KEY_ANNOUNCEMENTS_PREFIX = "announcements_"
        private const val KEY_HOD_ANNOUNCEMENTS_PREFIX = "hod_announcements_"
        private const val KEY_NOTIF_PREFS_PREFIX = "notif_prefs_"
        private const val KEY_GITHUB_REPO_PREFIX = "github_repo_"
        private const val KEY_GITHUB_ACTIVITY_PREFIX = "github_activity_"
        private const val KEY_GITHUB_ACCESS_TOKEN = "github_access_token"
        private const val KEY_TEAM_DOCS_PREFIX = "team_docs_"
        private const val KEY_DOC_DETAILS_PREFIX = "doc_details_"
        private const val KEY_TEAM_DELIVERABLES_PREFIX = "team_deliverables_"
        private const val KEY_HOD_DELIVERABLES_PREFIX = "hod_deliverables_"
        private const val KEY_GUIDE_SUBMISSIONS_PREFIX = "guide_submissions_"
        private const val KEY_SUBMISSION_HISTORY_PREFIX = "sub_history_"
        private const val KEY_HOD_ANALYTICS_SUMMARY_PREFIX = "hod_analytics_summary_"
        private const val KEY_PROJECT_PROGRESS_ANALYTICS_PREFIX = "proj_progress_analytics_"
        private const val KEY_FACULTY_WORKLOAD_ANALYTICS_PREFIX = "fac_workload_analytics_"
        private const val KEY_REVIEW_ANALYTICS_PREFIX = "review_analytics_"
        private const val KEY_DELIVERABLE_ANALYTICS_PREFIX = "deliv_analytics_"
        private const val KEY_AUDIT_LOGS = "hod_audit_logs_cache"
        private const val KEY_DEPARTMENT_PREFIX = "dept_"

        @Volatile
        private var instance: DevRolePreferences? = null

        fun getInstance(context: Context): DevRolePreferences {
            return instance ?: synchronized(this) {
                instance ?: DevRolePreferences(context).also { instance = it }
            }
        }
    }
}
