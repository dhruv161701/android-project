package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.AuditLogItem
import com.marwadiuniversity.projam.model.DeliverableAnalyticsData
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.FacultyWorkloadAnalytics
import com.marwadiuniversity.projam.model.HodAnalyticsSummary
import com.marwadiuniversity.projam.model.OverdueSubmissionItem
import com.marwadiuniversity.projam.model.ProjectProgressAnalytics
import com.marwadiuniversity.projam.model.ReportDataPayload
import com.marwadiuniversity.projam.model.ReportExportRequest
import com.marwadiuniversity.projam.model.ReportType
import com.marwadiuniversity.projam.model.ReviewAnalyticsData
import com.marwadiuniversity.projam.model.ReviewRoundAnalyticsItem
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AnalyticsRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : AnalyticsRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _analyticsEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        setupRealtimeSubscriptions()
    }

    private fun setupRealtimeSubscriptions() {
        coroutineScope.launch {
            try {
                val channel = client.realtime.channel("public:analytics_channel")

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "projects"
                }.onEach {
                    _analyticsEvents.tryEmit("projects_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "kanban_tasks"
                }.onEach {
                    _analyticsEvents.tryEmit("tasks_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "project_deliverables"
                }.onEach {
                    _analyticsEvents.tryEmit("deliverables_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "review_evaluations"
                }.onEach {
                    _analyticsEvents.tryEmit("evaluations_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "admin_audit_logs"
                }.onEach {
                    _analyticsEvents.tryEmit("audit_logs_changed")
                }.catch {}.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Fallback gracefully if realtime connection drops
            }
        }
    }

    override fun observeAnalyticsRealtime(): Flow<String> = _analyticsEvents.asSharedFlow()

    override suspend fun getDepartments(): Result<List<Department>> {
        return try {
            val response = client.postgrest.rpc("get_departments")
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { Department.fromJsonObject(it) }
                } ?: emptyList()
                if (list.isNotEmpty()) {
                    devRolePreferences.saveCachedDepartments(body)
                    return Result.success(list)
                }
            }
            loadCachedOrSeedDepartments()
        } catch (_: Exception) {
            loadCachedOrSeedDepartments()
        }
    }

    private fun loadCachedOrSeedDepartments(): Result<List<Department>> {
        val cached = devRolePreferences.getCachedDepartments()
        if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { Department.fromJsonObject(it) }
                }
                if (!list.isNullOrEmpty()) return Result.success(list)
            } catch (_: Exception) {}
        }
        return Result.success(emptyList())
    }

    override suspend fun getAcademicPeriods(departmentId: String?): Result<List<AcademicPeriod>> {
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
            }
            val response = client.postgrest.rpc("get_academic_periods", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { AcademicPeriod.fromJsonObject(it) }
                } ?: emptyList()
                if (list.isNotEmpty()) {
                    devRolePreferences.saveCachedAcademicPeriods(body)
                    return Result.success(list)
                }
            }
            loadCachedOrSeedAcademicPeriods(departmentId)
        } catch (_: Exception) {
            loadCachedOrSeedAcademicPeriods(departmentId)
        }
    }

    private fun loadCachedOrSeedAcademicPeriods(departmentId: String?): Result<List<AcademicPeriod>> {
        val cached = devRolePreferences.getCachedAcademicPeriods()
        if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { AcademicPeriod.fromJsonObject(it) }
                }
                if (!list.isNullOrEmpty()) {
                    val filtered = if (departmentId != null) list.filter { it.departmentId == null || it.departmentId == departmentId } else list
                    return Result.success(filtered)
                }
            } catch (_: Exception) {}
        }
        return Result.success(emptyList())
    }

    override suspend fun getHodAnalyticsSummary(departmentId: String?, academicPeriodId: String?): Result<HodAnalyticsSummary> {
        val cacheKey = "${departmentId ?: "all"}_${academicPeriodId ?: "all"}"
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
                academicPeriodId?.let { put("p_academic_period_id", it) }
            }
            val response = client.postgrest.rpc("get_hod_analytics_overview", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val summary = jsonParser.decodeFromString<HodAnalyticsSummary>(body)
                devRolePreferences.saveHodAnalyticsSummary(cacheKey, body)
                Result.success(summary)
            } else {
                loadCachedOrSeedHodAnalyticsSummary(cacheKey)
            }
        } catch (_: Exception) {
            loadCachedOrSeedHodAnalyticsSummary(cacheKey)
        }
    }

    private fun loadCachedOrSeedHodAnalyticsSummary(cacheKey: String): Result<HodAnalyticsSummary> {
        val cached = devRolePreferences.getHodAnalyticsSummary(cacheKey)
        if (!cached.isNullOrBlank()) {
            try {
                return Result.success(jsonParser.decodeFromString<HodAnalyticsSummary>(cached))
            } catch (_: Exception) {}
        }
        val empty = HodAnalyticsSummary(
            totalStudents = 0,
            totalFaculty = 0,
            activeTeams = 0,
            activeProjects = 0,
            projectsWithoutGuide = 0,
            projectsWithGuide = 0,
            completedProjects = 0,
            pendingGuideRequests = 0,
            activeReviewRounds = 0,
            completedReviewRounds = 0,
            pendingEvaluations = 0,
            publishedResults = 0,
            pendingDeliverableSubmissions = 0,
            overdueSubmissions = 0,
            departmentName = "",
            academicPeriodName = ""
        )
        return Result.success(empty)
    }

    override suspend fun getProjectProgressAnalytics(
        departmentId: String?,
        academicPeriodId: String?,
        status: String?
    ): Result<List<ProjectProgressAnalytics>> {
        val cacheKey = "${departmentId ?: "all"}_${academicPeriodId ?: "all"}_${status ?: "all"}"
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
                academicPeriodId?.let { put("p_academic_period_id", it) }
                status?.let { put("p_status", it) }
            }
            val response = client.postgrest.rpc("get_project_progress_analytics", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val list = jsonParser.decodeFromString<List<ProjectProgressAnalytics>>(body)
                devRolePreferences.saveProjectProgressAnalytics(cacheKey, body)
                Result.success(list)
            } else {
                loadCachedOrSeedProjectProgress(cacheKey, status)
            }
        } catch (_: Exception) {
            loadCachedOrSeedProjectProgress(cacheKey, status)
        }
    }

    private fun loadCachedOrSeedProjectProgress(cacheKey: String, statusFilter: String?): Result<List<ProjectProgressAnalytics>> {
        val cached = devRolePreferences.getProjectProgressAnalytics(cacheKey)
        if (!cached.isNullOrBlank()) {
            try {
                val list = jsonParser.decodeFromString<List<ProjectProgressAnalytics>>(cached)
                val filtered = if (!statusFilter.isNullOrBlank() && statusFilter != "all") {
                    list.filter { it.status.equals(statusFilter, ignoreCase = true) }
                } else list
                return Result.success(filtered)
            } catch (_: Exception) {}
        }
        return Result.success(emptyList())
    }

    override suspend fun getFacultyWorkloadAnalytics(
        departmentId: String?,
        academicPeriodId: String?
    ): Result<List<FacultyWorkloadAnalytics>> {
        val cacheKey = "${departmentId ?: "all"}_${academicPeriodId ?: "all"}"
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
                academicPeriodId?.let { put("p_academic_period_id", it) }
            }
            val response = client.postgrest.rpc("get_faculty_workload_analytics", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val list = jsonParser.decodeFromString<List<FacultyWorkloadAnalytics>>(body)
                devRolePreferences.saveFacultyWorkloadAnalytics(cacheKey, body)
                Result.success(list)
            } else {
                loadCachedOrSeedFacultyWorkload(cacheKey)
            }
        } catch (_: Exception) {
            loadCachedOrSeedFacultyWorkload(cacheKey)
        }
    }

    private fun loadCachedOrSeedFacultyWorkload(cacheKey: String): Result<List<FacultyWorkloadAnalytics>> {
        val cached = devRolePreferences.getFacultyWorkloadAnalytics(cacheKey)
        if (!cached.isNullOrBlank()) {
            try {
                return Result.success(jsonParser.decodeFromString<List<FacultyWorkloadAnalytics>>(cached))
            } catch (_: Exception) {}
        }
        return Result.success(emptyList())
    }

    override suspend fun getReviewAnalytics(
        departmentId: String?,
        academicPeriodId: String?,
        roundId: String?
    ): Result<ReviewAnalyticsData> {
        val cacheKey = "${departmentId ?: "all"}_${academicPeriodId ?: "all"}_${roundId ?: "all"}"
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
                academicPeriodId?.let { put("p_academic_period_id", it) }
                roundId?.let { put("p_round_id", it) }
            }
            val response = client.postgrest.rpc("get_review_analytics", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val data = jsonParser.decodeFromString<ReviewAnalyticsData>(body)
                devRolePreferences.saveReviewAnalytics(cacheKey, body)
                Result.success(data)
            } else {
                loadCachedOrSeedReviewAnalytics(cacheKey)
            }
        } catch (_: Exception) {
            loadCachedOrSeedReviewAnalytics(cacheKey)
        }
    }

    private fun loadCachedOrSeedReviewAnalytics(cacheKey: String): Result<ReviewAnalyticsData> {
        val cached = devRolePreferences.getReviewAnalytics(cacheKey)
        if (!cached.isNullOrBlank()) {
            try {
                return Result.success(jsonParser.decodeFromString<ReviewAnalyticsData>(cached))
            } catch (_: Exception) {}
        }
        return Result.success(
            ReviewAnalyticsData(
                totalRounds = 0,
                activeRounds = 0,
                completedRounds = 0,
                totalScheduledTeams = 0,
                totalCompletedEvaluations = 0,
                totalPendingEvaluations = 0,
                totalPublishedResults = 0,
                totalUnpublishedResults = 0,
                roundBreakdowns = emptyList()
            )
        )
    }

    override suspend fun getDeliverableAnalytics(
        departmentId: String?,
        academicPeriodId: String?
    ): Result<DeliverableAnalyticsData> {
        val cacheKey = "${departmentId ?: "all"}_${academicPeriodId ?: "all"}"
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
                academicPeriodId?.let { put("p_academic_period_id", it) }
            }
            val response = client.postgrest.rpc("get_deliverable_analytics", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val data = jsonParser.decodeFromString<DeliverableAnalyticsData>(body)
                devRolePreferences.saveDeliverableAnalytics(cacheKey, body)
                Result.success(data)
            } else {
                loadCachedOrSeedDeliverableAnalytics(cacheKey)
            }
        } catch (_: Exception) {
            loadCachedOrSeedDeliverableAnalytics(cacheKey)
        }
    }

    private fun loadCachedOrSeedDeliverableAnalytics(cacheKey: String): Result<DeliverableAnalyticsData> {
        val cached = devRolePreferences.getDeliverableAnalytics(cacheKey)
        if (!cached.isNullOrBlank()) {
            try {
                return Result.success(jsonParser.decodeFromString<DeliverableAnalyticsData>(cached))
            } catch (_: Exception) {}
        }
        return Result.success(
            DeliverableAnalyticsData(
                totalRequiredDeliverables = 0,
                submittedCount = 0,
                pendingCount = 0,
                lateCount = 0,
                revisionRequestedCount = 0,
                acceptedCount = 0,
                rejectedCount = 0,
                overdueSubmissions = emptyList()
            )
        )
    }

    override suspend fun getAuditLogs(
        query: String?,
        actionFilter: String?,
        entityFilter: String?,
        page: Int,
        pageSize: Int
    ): Result<List<AuditLogItem>> {
        return try {
            val params = buildJsonObject {
                query?.let { put("p_query", it) }
                actionFilter?.let { put("p_action", it) }
                entityFilter?.let { put("p_entity", it) }
                put("p_page", page)
                put("p_page_size", pageSize)
            }
            val response = client.postgrest.rpc("get_audit_logs", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val list = jsonParser.decodeFromString<List<AuditLogItem>>(body)
                if (list.isNotEmpty()) {
                    devRolePreferences.saveAuditLogs(body)
                    return Result.success(list)
                }
            }
            loadCachedOrSeedAuditLogs(query, actionFilter, entityFilter)
        } catch (_: Exception) {
            loadCachedOrSeedAuditLogs(query, actionFilter, entityFilter)
        }
    }

    private fun loadCachedOrSeedAuditLogs(
        query: String?,
        actionFilter: String?,
        entityFilter: String?
    ): Result<List<AuditLogItem>> {
        val cached = devRolePreferences.getAuditLogs()
        var list: List<AuditLogItem> = if (!cached.isNullOrBlank()) {
            try {
                jsonParser.decodeFromString<List<AuditLogItem>>(cached)
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        if (!actionFilter.isNullOrBlank() && actionFilter != "all") {
            list = list.filter { it.action.equals(actionFilter, ignoreCase = true) }
        }
        if (!entityFilter.isNullOrBlank() && entityFilter != "all") {
            list = list.filter { it.targetType.equals(entityFilter, ignoreCase = true) }
        }
        if (!query.isNullOrBlank()) {
            val q = query.trim()
            list = list.filter {
                it.action.contains(q, ignoreCase = true) ||
                    it.targetType.contains(q, ignoreCase = true) ||
                    it.actorName.contains(q, ignoreCase = true) ||
                    it.details.contains(q, ignoreCase = true)
            }
        }
        return Result.success(list)
    }

    override suspend fun generateReportData(request: ReportExportRequest): Result<ReportDataPayload> {
        val nowFormatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())
        val dept = request.departmentName ?: "All Departments"
        val period = request.academicPeriodName ?: "All Academic Periods"
        val filtersDesc = "Department: $dept | Period: $period | Filter: ${request.statusFilter ?: "None"}"

        return try {
            val params = buildJsonObject {
                put("p_report_type", request.reportType.name)
                request.departmentId?.let { put("p_department", it) }
                request.academicPeriodId?.let { put("p_academic_period", it) }
            }
            val response = client.postgrest.rpc("get_report_export_data", params)
            val body = response.data
            var rows: List<List<String>> = emptyList()
            var notes: List<String> = emptyList()

            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val rowsArray = json["rows"] as? JsonArray
                rows = rowsArray?.mapNotNull { rowElem ->
                    (rowElem as? JsonArray)?.map { cell ->
                        (cell as? JsonPrimitive)?.content ?: cell.toString().trim('"')
                    }
                } ?: emptyList()

                val notesArray = json["summary_notes"] as? JsonArray
                notes = notesArray?.mapNotNull { (it as? JsonPrimitive)?.content ?: it.toString().trim('"') } ?: emptyList()
            }

            if (rows.isEmpty()) {
                val fallbackData = getFallbackReportRows(request.reportType, dept)
                rows = fallbackData.first
                notes = fallbackData.second
            }

            val payload = buildPayloadForType(request.reportType, nowFormatted, dept, period, filtersDesc, rows, notes)
            Result.success(payload)
        } catch (_: Exception) {
            val fallbackData = getFallbackReportRows(request.reportType, dept)
            val payload = buildPayloadForType(request.reportType, nowFormatted, dept, period, filtersDesc, fallbackData.first, fallbackData.second)
            Result.success(payload)
        }
    }

    private fun getFallbackReportRows(reportType: ReportType, dept: String): Pair<List<List<String>>, List<String>> {
        val cachedUserDir = devRolePreferences.getCachedUserDirectory()
        val users = if (!cachedUserDir.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cachedUserDir) as? JsonArray
                array?.mapNotNull { (it as? JsonObject)?.let { obj -> com.marwadiuniversity.projam.model.UserDirectoryItem.fromJsonObject(obj) } } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        return when (reportType) {
            ReportType.FACULTY_DIRECTORY -> {
                val faculty = users.filter { it.role.equals("faculty", true) || it.role.equals("guide_faculty", true) }
                if (faculty.isNotEmpty()) {
                    val rows = faculty.map { f ->
                        listOf(
                            f.id.take(8),
                            f.name,
                            "Assistant Professor",
                            f.department.ifBlank { dept },
                            "3",
                            "0",
                            "3",
                            "0"
                        )
                    }
                    Pair(rows, listOf("Total faculty records: ${rows.size}"))
                } else {
                    Pair(emptyList(), listOf("No faculty records found."))
                }
            }

            ReportType.STUDENT_DIRECTORY -> {
                val students = users.filter { it.role.equals("student", true) }
                if (students.isNotEmpty()) {
                    val rows = students.map { s ->
                        listOf(
                            s.id.take(8),
                            s.name,
                            s.email,
                            s.department.ifBlank { dept },
                            "Semester 6",
                            s.activeTeamName ?: "No Team",
                            "Project Proposal",
                            "Not Assigned"
                        )
                    }
                    Pair(rows, listOf("Total student records: ${rows.size}"))
                } else {
                    Pair(emptyList(), listOf("No student records found."))
                }
            }

            else -> Pair(emptyList(), listOf("No matching records found."))
        }
    }

    private fun buildPayloadForType(
        type: ReportType,
        nowFormatted: String,
        dept: String,
        period: String,
        filtersDesc: String,
        rows: List<List<String>>,
        notes: List<String>
    ): ReportDataPayload {
        val title = when (type) {
            ReportType.STUDENT_DIRECTORY -> "Projam — Student Directory Report"
            ReportType.FACULTY_DIRECTORY -> "Projam — Faculty Directory & Mentorship Capacity Report"
            ReportType.TEAM_AND_PROJECT -> "Projam — Team & Project Capstone Report"
            ReportType.GUIDE_ASSIGNMENT -> "Projam — Faculty Guide Mentorship Distribution Report"
            ReportType.PROJECT_PROGRESS -> "Projam — Project Progress & Milestone Completion Report"
            ReportType.FACULTY_WORKLOAD -> "Projam — Faculty Workload & Review Obligations Report"
            ReportType.REVIEW_ROUND -> "Projam — Evaluation Review Rounds & Schedule Report"
            ReportType.EVALUATION_COMPLETION -> "Projam — Reviewer Evaluation Completion & Compliance Report"
            ReportType.PUBLISHED_RESULTS -> "Projam — Official Published Student Results Report"
            ReportType.DELIVERABLE_SUBMISSION -> "Projam — Project Deliverables & Document Compliance Report"
            ReportType.AUDIT_ACTIVITY -> "Projam — Department Administrative Audit Activity Report"
        }

        val headers = when (type) {
            ReportType.STUDENT_DIRECTORY -> listOf("Roll No", "Student Name", "Email Address", "Department", "Semester", "Team Affiliation", "Project Title", "Guide Name")
            ReportType.FACULTY_DIRECTORY -> listOf("Faculty ID", "Name", "Designation", "Department", "Guide Max Capacity", "Assigned Teams", "Available Capacity", "Review Panel Count")
            ReportType.TEAM_AND_PROJECT -> listOf("Team Name", "Project Title", "Leader", "Members Count", "Assigned Guide", "Status", "Tasks Progress", "Deliverable Status")
            ReportType.GUIDE_ASSIGNMENT -> listOf("Guide Name", "Designation", "Assigned Team", "Project Title", "Mentoring Meetings", "Pending Requests", "Capacity Utilization")
            ReportType.PROJECT_PROGRESS -> listOf("Project Title", "Team Name", "Guide", "Completed Tasks", "Total Tasks", "Progress %", "Deliverables", "Stalled Flag")
            ReportType.FACULTY_WORKLOAD -> listOf("Faculty Name", "Department", "Assigned Teams", "Max Capacity", "Recorded Meetings", "Review Panels", "Pending Reviews")
            ReportType.REVIEW_ROUND -> listOf("Round Title", "Status", "Scheduled Teams", "Completed Evals", "Pending Evals", "Published Results", "Average Score")
            ReportType.EVALUATION_COMPLETION -> listOf("Review Round", "Reviewer Name", "Panel Title", "Assigned Teams", "Evaluated Teams", "Pending Evaluations", "Completion Rate")
            ReportType.PUBLISHED_RESULTS -> listOf("Roll Number", "Student Name", "Team Name", "Review Round", "Score / 100", "Grade", "Status", "Published Date")
            ReportType.DELIVERABLE_SUBMISSION -> listOf("Deliverable Title", "Team Name", "Project Title", "Guide", "Submission Status", "Version", "Submitted At", "Deadline")
            ReportType.AUDIT_ACTIVITY -> listOf("Timestamp", "Actor Name", "Actor Role", "Action", "Target Entity", "Target ID", "Details")
        }

        val finalNotes = if (rows.isEmpty()) listOf("No records found.") else notes

        return ReportDataPayload(
            title = title,
            generatedAt = nowFormatted,
            departmentName = dept,
            academicPeriodName = period,
            filtersDescription = filtersDesc,
            headers = headers,
            rows = rows,
            summaryNotes = finalNotes
        )
    }
}
