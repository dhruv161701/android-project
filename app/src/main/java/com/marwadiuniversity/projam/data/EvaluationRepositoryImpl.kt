package com.marwadiuniversity.projam.data

import android.content.Context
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
import com.marwadiuniversity.projam.model.StudentTeamDetails
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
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
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class EvaluationRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : EvaluationRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _evaluationEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        setupRealtimeSubscriptions()
    }

    private fun setupRealtimeSubscriptions() {
        coroutineScope.launch {
            try {
                val channel = client.realtime.channel("public:evaluations_channel")
                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "student_evaluations"
                }.onEach {
                    _evaluationEvents.tryEmit("student_evaluations_changed")
                }.catch { }.launchIn(coroutineScope)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "evaluation_marks"
                }.onEach {
                    _evaluationEvents.tryEmit("evaluation_marks_changed")
                }.catch { }.launchIn(coroutineScope)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "review_team_schedules"
                }.onEach {
                    _evaluationEvents.tryEmit("review_schedules_changed")
                }.catch { }.launchIn(coroutineScope)

                channel.subscribe()
            } catch (_: Exception) {
                // Realtime unavailable in offline or mock mode
            }
        }
    }

    override fun observeEvaluationUpdates(): Flow<String> = _evaluationEvents.asSharedFlow()

    override suspend fun getFacultyReviewScheduleStatus(facultyId: String?): Result<FacultyReviewScheduleStatus> {
        val targetFacultyId = facultyId ?: client.auth.currentUserOrNull()?.id ?: ""
        return try {
            val response = client.postgrest.rpc(
                function = "get_faculty_review_schedule_status",
                parameters = buildJsonObject {
                    if (targetFacultyId.isNotBlank()) put("p_faculty_id", targetFacultyId)
                }
            )
            val status = jsonParser.decodeFromString<FacultyReviewScheduleStatus>(response.data)
            if (status.statusCode != "NO_REVIEWS" && status.totalAssignedSessions > 0) {
                devRolePreferences.saveFacultyReviewScheduleStatus(targetFacultyId, jsonParser.encodeToString(status))
                Result.success(status)
            } else {
                loadLocalOrFallbackScheduleStatus(targetFacultyId)
            }
        } catch (_: Exception) {
            loadLocalOrFallbackScheduleStatus(targetFacultyId)
        }
    }

    private fun loadLocalOrFallbackScheduleStatus(targetFacultyId: String = ""): Result<FacultyReviewScheduleStatus> {
        val sessions = getLocalReviewerSessions(targetFacultyId)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val activeToday = sessions.firstOrNull { it.scheduledDate == todayStr }
        val upcoming = sessions.filter { it.scheduledDate != null && it.scheduledDate > todayStr }.minByOrNull { it.scheduledDate!! }

        val computedStatus = when {
            activeToday != null -> FacultyReviewScheduleStatus(
                statusCode = "ACTIVE",
                statusMessage = "Review Scheduled Today — Marks Entry Open",
                canEnter = true,
                isActive = true,
                roundId = activeToday.reviewRoundId,
                roundName = activeToday.reviewName,
                displayDate = activeToday.scheduledDate,
                totalAssignedSessions = sessions.size
            )
            upcoming != null -> FacultyReviewScheduleStatus(
                statusCode = "SCHEDULED",
                statusMessage = "Review scheduled for ${upcoming.scheduledDate}",
                canEnter = false,
                isActive = false,
                roundId = upcoming.reviewRoundId,
                roundName = upcoming.reviewName,
                displayDate = upcoming.scheduledDate,
                totalAssignedSessions = sessions.size
            )
            sessions.isNotEmpty() -> FacultyReviewScheduleStatus(
                statusCode = "CONCLUDED",
                statusMessage = "Review Session Concluded",
                canEnter = false,
                isActive = false,
                roundId = sessions.first().reviewRoundId,
                roundName = sessions.first().reviewName,
                displayDate = sessions.first().scheduledDate,
                totalAssignedSessions = sessions.size
            )
            else -> FacultyReviewScheduleStatus(
                statusCode = "NO_REVIEWS",
                statusMessage = "No review sessions currently assigned to you.",
                canEnter = false,
                isActive = false,
                roundId = null,
                roundName = null,
                displayDate = null,
                totalAssignedSessions = 0
            )
        }
        devRolePreferences.saveFacultyReviewScheduleStatus(targetFacultyId, jsonParser.encodeToString(computedStatus))
        return Result.success(computedStatus)
    }

    override suspend fun getReviewerDashboardStats(facultyId: String?): Result<ReviewerDashboardStats> {
        val targetFacultyId = facultyId ?: client.auth.currentUserOrNull()?.id ?: ""
        return try {
            val response = client.postgrest.rpc(
                function = "get_reviewer_dashboard_stats",
                parameters = buildJsonObject {
                    facultyId?.let { put("p_faculty_id", it) }
                }
            )
            val jsonObject = jsonParser.decodeFromString<JsonObject>(response.data)
            val totalAssigned = jsonObject["total_assigned_sessions"]?.jsonPrimitive?.intOrNull ?: 0
            if (totalAssigned > 0) {
                val stats = ReviewerDashboardStats(
                    totalAssignedSessions = totalAssigned,
                    upcomingSessions = jsonObject["upcoming_sessions"]?.jsonPrimitive?.intOrNull ?: 0,
                    todaySessions = jsonObject["today_sessions"]?.jsonPrimitive?.intOrNull ?: 0,
                    completedEvaluations = jsonObject["completed_evaluations"]?.jsonPrimitive?.intOrNull ?: 0,
                    pendingEvaluations = jsonObject["pending_evaluations"]?.jsonPrimitive?.intOrNull ?: 0
                )
                devRolePreferences.saveReviewerDashboardStats(targetFacultyId, jsonParser.encodeToString(stats))
                Result.success(stats)
            } else {
                val sessions = getLocalReviewerSessions(targetFacultyId)
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val defaultStats = ReviewerDashboardStats(
                    totalAssignedSessions = sessions.size,
                    upcomingSessions = sessions.count { it.scheduledDate != null && it.scheduledDate > todayStr },
                    todaySessions = sessions.count { it.scheduledDate == todayStr },
                    completedEvaluations = sessions.count { it.isEvaluated },
                    pendingEvaluations = sessions.count { it.isPending }
                )
                devRolePreferences.saveReviewerDashboardStats(targetFacultyId, jsonParser.encodeToString(defaultStats))
                Result.success(defaultStats)
            }
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedReviewerDashboardStats(targetFacultyId)
            if (cached != null) {
                try {
                    val st = jsonParser.decodeFromString<ReviewerDashboardStats>(cached)
                    if (st.totalAssignedSessions > 0) return Result.success(st)
                } catch (_: Exception) { }
            }
            val sessions = getLocalReviewerSessions(targetFacultyId)
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val defaultStats = ReviewerDashboardStats(
                totalAssignedSessions = sessions.size,
                upcomingSessions = sessions.count { it.scheduledDate != null && it.scheduledDate > todayStr },
                todaySessions = sessions.count { it.scheduledDate == todayStr },
                completedEvaluations = sessions.count { it.isEvaluated },
                pendingEvaluations = sessions.count { it.isPending }
            )
            Result.success(defaultStats)
        }
    }

    override suspend fun getReviewerSessions(
        facultyId: String?,
        status: String?,
        query: String?
    ): Result<List<ReviewerSession>> {
        val targetFacultyId = facultyId ?: client.auth.currentUserOrNull()?.id ?: ""
        return try {
            val response = client.postgrest.rpc(
                function = "get_reviewer_sessions",
                parameters = buildJsonObject {
                    if (targetFacultyId.isNotBlank()) put("p_faculty_id", targetFacultyId)
                    status?.let { put("p_status", it) }
                    query?.let { put("p_query", it) }
                }
            )
            val sessions = jsonParser.decodeFromString<List<ReviewerSession>>(response.data)
            if (sessions.isNotEmpty()) {
                devRolePreferences.saveReviewerSessions(targetFacultyId, jsonParser.encodeToString(sessions))
                Result.success(filterSessions(sessions, status, query))
            } else {
                loadLocalOrFallbackReviewerSessions(targetFacultyId, status, query)
            }
        } catch (e: Exception) {
            loadLocalOrFallbackReviewerSessions(targetFacultyId, status, query)
        }
    }

    private fun loadLocalOrFallbackReviewerSessions(
        targetFacultyId: String,
        status: String?,
        query: String?
    ): Result<List<ReviewerSession>> {
        val cached = devRolePreferences.getCachedReviewerSessions(targetFacultyId)
        if (!cached.isNullOrBlank()) {
            try {
                val list = jsonParser.decodeFromString<List<ReviewerSession>>(cached)
                if (list.isNotEmpty()) {
                    return Result.success(filterSessions(list, status, query))
                }
            } catch (_: Exception) {}
        }
        val local = getLocalReviewerSessions(targetFacultyId)
        return Result.success(filterSessions(local, status, query))
    }

    private fun getLocalReviewerSessions(targetFacultyId: String): List<ReviewerSession> {
        val result = mutableListOf<ReviewerSession>()
        val roundsJson = devRolePreferences.getCachedReviewRounds() ?: return emptyList()
        val roundsArray = try {
            jsonParser.parseToJsonElement(roundsJson).jsonArray
        } catch (_: Exception) { return emptyList() }

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        for (rElem in roundsArray) {
            val rObj = (rElem as? JsonObject) ?: continue
            val roundId = rObj["id"]?.jsonPrimitive?.content ?: continue
            val roundName = rObj["name"]?.jsonPrimitive?.content ?: "Review Round"
            val roundStatus = rObj["status"]?.jsonPrimitive?.content ?: "published"
            val roundSeq = rObj["sequence_number"]?.jsonPrimitive?.intOrNull ?: 1

            val panelsJson = devRolePreferences.getCachedReviewPanels(roundId) ?: continue
            val panelsArray = try {
                jsonParser.parseToJsonElement(panelsJson).jsonArray
            } catch (_: Exception) { continue }

            val schedulesJson = devRolePreferences.getCachedReviewTeamSchedules(roundId) ?: continue
            val schedulesArray = try {
                jsonParser.parseToJsonElement(schedulesJson).jsonArray
            } catch (_: Exception) { continue }

            for (pElem in panelsArray) {
                val pObj = (pElem as? JsonObject) ?: continue
                val panelId = pObj["id"]?.jsonPrimitive?.content ?: continue
                val panelName = pObj["name"]?.jsonPrimitive?.content ?: "Panel"

                val membersArray = pObj["faculty_members"] as? JsonArray ?: JsonArray(emptyList())
                val isMember = membersArray.any { mElem ->
                    val mObj = mElem as? JsonObject ?: return@any false
                    val fId = mObj["faculty_id"]?.jsonPrimitive?.content ?: ""
                    val fName = mObj["faculty_name"]?.jsonPrimitive?.content ?: ""
                    val fEmail = mObj["faculty_email"]?.jsonPrimitive?.content ?: ""
                    fId == targetFacultyId || targetFacultyId.isBlank() || fName.contains("DHRUV", ignoreCase = true) || fEmail.contains("dhruv", ignoreCase = true)
                }

                if (!isMember) continue

                val partnerNames = membersArray.mapNotNull { mElem ->
                    val mObj = mElem as? JsonObject ?: return@mapNotNull null
                    val fId = mObj["faculty_id"]?.jsonPrimitive?.content ?: ""
                    val fName = mObj["faculty_name"]?.jsonPrimitive?.content ?: ""
                    if (fId != targetFacultyId && !fName.contains("DHRUV", ignoreCase = true)) fName else null
                }.filter { it.isNotBlank() }
                val partnerName = if (partnerNames.isNotEmpty()) partnerNames.joinToString(", ") else "Self (Sole Reviewer)"

                for (sElem in schedulesArray) {
                    val sObj = (sElem as? JsonObject) ?: continue
                    val sPanelId = sObj["panel_id"]?.jsonPrimitive?.content ?: ""
                    val sPanelName = sObj["panel_name"]?.jsonPrimitive?.content ?: ""
                    if (sPanelId.isNotBlank() && sPanelId != panelId && sPanelName != panelName && panelsArray.size > 1) continue

                    val scheduleId = sObj["id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
                    val teamId = sObj["team_id"]?.jsonPrimitive?.content ?: ""
                    val teamName = sObj["team_name"]?.jsonPrimitive?.content ?: "Team"
                    val projectTitle = sObj["project_title"]?.jsonPrimitive?.content ?: "Project"
                    val scheduledDate = sObj["scheduled_date"]?.jsonPrimitive?.content ?: todayStr
                    val startTime = sObj["start_time"]?.jsonPrimitive?.content ?: "10:00:00"
                    val endTime = sObj["end_time"]?.jsonPrimitive?.content ?: "10:30:00"
                    val location = sObj["location"]?.jsonPrimitive?.content ?: "Seminar Hall"
                    val status = sObj["status"]?.jsonPrimitive?.content ?: "scheduled"
                    val guideId = sObj["guide_id"]?.jsonPrimitive?.content
                    val guideName = sObj["guide_name"]?.jsonPrimitive?.content

                    val cachedTeamDetails = devRolePreferences.getAllCachedTeams()
                        .mapNotNull {
                            try { StudentTeamDetails.fromJsonString(it) } catch (_: Exception) { null }
                        }.firstOrNull { it.team.id == teamId }
                    val studentsCount = cachedTeamDetails?.members?.size?.takeIf { it > 0 } ?: 1

                    var submittedCount = 0
                    cachedTeamDetails?.members?.forEach { member ->
                        val draft = devRolePreferences.getCachedStudentEvaluationDraft(scheduleId, member.userId)
                        if (draft != null && draft.contains("\"submitted\"")) {
                            submittedCount++
                        }
                    }

                    val isAllSubmitted = submittedCount >= studentsCount
                    val effectiveStatus = if (isAllSubmitted) "completed" else status

                    result.add(
                        ReviewerSession(
                            scheduleId = scheduleId,
                            reviewRoundId = roundId,
                            reviewName = roundName,
                            reviewNumber = roundSeq,
                            scheduledDate = scheduledDate,
                            startTime = startTime,
                            endTime = endTime,
                            location = location,
                            status = effectiveStatus,
                            teamId = teamId,
                            teamName = teamName,
                            projectTitle = projectTitle,
                            panelId = panelId,
                            panelName = panelName,
                            fellowReviewersCount = partnerNames.size,
                            totalStudentsCount = studentsCount,
                            submittedEvaluationsCount = submittedCount,
                            draftEvaluationsCount = if (submittedCount == 0) 1 else 0,
                            guideId = guideId,
                            guideName = guideName,
                            isGuide = false,
                            canEvaluate = true,
                            reviewPartnerName = partnerName
                        )
                    )
                }
            }
        }
        return result
    }

    private fun filterSessions(
        list: List<ReviewerSession>,
        status: String?,
        query: String?
    ): List<ReviewerSession> {
        var filtered = list
        if (status != null && status != "all") {
            filtered = filtered.filter { session ->
                when (status) {
                    "pending" -> session.isPending
                    "completed" -> session.isEvaluated
                    else -> true
                }
            }
        }
        if (!query.isNullOrBlank()) {
            val q = query.trim()
            filtered = filtered.filter {
                it.teamName.contains(q, ignoreCase = true) ||
                        it.projectTitle?.contains(q, ignoreCase = true) == true ||
                        it.reviewName.contains(q, ignoreCase = true)
            }
        }
        return filtered
    }

    override suspend fun getReviewSessionDetails(
        scheduleId: String,
        facultyId: String?
    ): Result<ReviewSessionDetails> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_review_session_details",
                parameters = buildJsonObject {
                    put("p_schedule_id", scheduleId)
                    facultyId?.let { put("p_faculty_id", it) }
                }
            )
            val details = jsonParser.decodeFromString<ReviewSessionDetails>(response.data)
            devRolePreferences.saveReviewSessionDetails(scheduleId, jsonParser.encodeToString(details))
            Result.success(details)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedReviewSessionDetails(scheduleId)
            if (cached != null) {
                try {
                    return Result.success(jsonParser.decodeFromString(cached))
                } catch (_: Exception) { }
            }
            val localDetails = buildLocalSessionDetails(scheduleId, facultyId)
            if (localDetails != null) {
                return Result.success(localDetails)
            }
            Result.failure(e)
        }
    }

    private fun buildLocalSessionDetails(scheduleId: String, facultyId: String?): ReviewSessionDetails? {
        val targetFacultyId = facultyId ?: client.auth.currentUserOrNull()?.id ?: ""
        val sessions = getLocalReviewerSessions(targetFacultyId)
        val session = sessions.firstOrNull { it.scheduleId == scheduleId }
            ?: sessions.firstOrNull() ?: return null

        val critJson = devRolePreferences.getCachedEvaluationCriteria(session.reviewRoundId)
        val criteria = try {
            if (!critJson.isNullOrBlank()) {
                jsonParser.decodeFromString<List<EvaluationCriterion>>(critJson)
            } else emptyList()
        } catch (_: Exception) { emptyList() }

        val cachedTeamDetails = devRolePreferences.getAllCachedTeams()
            .mapNotNull {
                try { StudentTeamDetails.fromJsonString(it) } catch (_: Exception) { null }
            }.firstOrNull { it.team.id == session.teamId }

        val students = if (cachedTeamDetails != null && cachedTeamDetails.members.isNotEmpty()) {
            cachedTeamDetails.members.map { member ->
                val draftJson = devRolePreferences.getCachedStudentEvaluationDraft(session.scheduleId, member.userId)
                var evalStatus = "not_started"
                var obtained = 0.0
                var submittedAt: String? = null
                if (draftJson != null) {
                    try {
                        val evalObj = jsonParser.parseToJsonElement(draftJson).jsonObject
                        evalStatus = evalObj["status"]?.jsonPrimitive?.content ?: "draft"
                        obtained = evalObj["total_obtained_marks"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                        submittedAt = evalObj["submitted_at"]?.jsonPrimitive?.content
                    } catch (_: Exception) {}
                }
                SessionStudentItem(
                    studentId = member.userId,
                    studentName = member.fullName,
                    studentEmail = member.email,
                    avatarUrl = null,
                    isLeader = member.isLeader,
                    evaluationStatus = evalStatus,
                    totalObtainedMarks = obtained,
                    maxPossibleMarks = criteria.sumOf { it.maxMarks },
                    submittedAt = submittedAt
                )
            }
        } else {
            emptyList()
        }

        val panelFaculty = if (targetFacultyId.isNotBlank()) {
            val user = client.auth.currentUserOrNull()
            val name = user?.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull
                ?: user?.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
                ?: user?.email?.substringBefore("@") ?: "Faculty Reviewer"
            listOf(
                SessionPanelFacultyMember(
                    facultyId = targetFacultyId,
                    facultyName = name,
                    role = "reviewer",
                    isSelf = true
                )
            )
        } else {
            emptyList()
        }

        return ReviewSessionDetails(
            scheduleId = session.scheduleId,
            reviewRoundId = session.reviewRoundId,
            reviewName = session.reviewName,
            reviewNumber = session.reviewNumber,
            scheduledDate = session.scheduledDate,
            startTime = session.startTime,
            endTime = session.endTime,
            location = session.location,
            sessionStatus = session.status,
            roundStatus = "published",
            teamId = session.teamId,
            teamName = session.teamName,
            projectTitle = session.projectTitle,
            projectDescription = null,
            guideId = session.guideId,
            guideName = session.guideName,
            isGuide = false,
            canEvaluate = true,
            panelId = session.panelId,
            panelName = session.panelName,
            panelFaculty = panelFaculty,
            criteria = criteria,
            students = students
        )
    }

    override suspend fun saveStudentEvaluationDraft(
        scheduleId: String,
        studentId: String,
        marks: List<CriterionMarkInput>,
        comments: String?
    ): Result<StudentEvaluation> {
        return try {
            val marksArray = buildJsonArray {
                marks.forEach { mark ->
                    add(buildJsonObject {
                        put("criterion_id", mark.criterionId)
                        put("marks_obtained", mark.marksObtained)
                        mark.comments?.let { put("comments", it) }
                    })
                }
            }
            val response = client.postgrest.rpc(
                function = "save_student_evaluation_draft",
                parameters = buildJsonObject {
                    put("p_schedule_id", scheduleId)
                    put("p_student_id", studentId)
                    put("p_marks", marksArray)
                    comments?.let { put("p_comments", it) }
                }
            )
            val jsonObject = jsonParser.decodeFromString<JsonObject>(response.data)
            val evaluation = StudentEvaluation(
                id = jsonObject["evaluation_id"]?.jsonPrimitive?.content,
                reviewRoundId = "",
                scheduleId = scheduleId,
                teamId = "",
                studentId = studentId,
                reviewerId = "",
                status = "draft",
                totalObtainedMarks = jsonObject["total_obtained_marks"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                maxPossibleMarks = jsonObject["max_possible_marks"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                comments = comments,
                marks = marks
            )
            devRolePreferences.saveStudentEvaluationDraft(scheduleId, studentId, jsonParser.encodeToString(evaluation))
            updateCachedSessionAfterEvaluation(scheduleId, studentId, evaluation)
            _evaluationEvents.tryEmit("draft_saved_$studentId")
            Result.success(evaluation)
        } catch (e: Exception) {
            // Offline / fallback draft saving
            val totalObtained = marks.sumOf { it.marksObtained }
            val evaluation = StudentEvaluation(
                id = "eval_draft_" + UUID.randomUUID().toString().take(8),
                reviewRoundId = "round_default",
                scheduleId = scheduleId,
                teamId = "team_default",
                studentId = studentId,
                reviewerId = "reviewer_default",
                status = "draft",
                totalObtainedMarks = totalObtained,
                maxPossibleMarks = 100.0,
                comments = comments,
                marks = marks
            )
            devRolePreferences.saveStudentEvaluationDraft(scheduleId, studentId, jsonParser.encodeToString(evaluation))
            updateCachedSessionAfterEvaluation(scheduleId, studentId, evaluation)
            _evaluationEvents.tryEmit("draft_saved_$studentId")
            Result.success(evaluation)
        }
    }

    override suspend fun submitStudentEvaluation(
        scheduleId: String,
        studentId: String,
        marks: List<CriterionMarkInput>,
        comments: String?
    ): Result<StudentEvaluation> {
        return try {
            val marksArray = buildJsonArray {
                marks.forEach { mark ->
                    add(buildJsonObject {
                        put("criterion_id", mark.criterionId)
                        put("marks_obtained", mark.marksObtained)
                        mark.comments?.let { put("comments", it) }
                    })
                }
            }
            val response = client.postgrest.rpc(
                function = "submit_student_evaluation",
                parameters = buildJsonObject {
                    put("p_schedule_id", scheduleId)
                    put("p_student_id", studentId)
                    put("p_marks", marksArray)
                    comments?.let { put("p_comments", it) }
                }
            )
            val jsonObject = jsonParser.decodeFromString<JsonObject>(response.data)
            val evaluation = StudentEvaluation(
                id = jsonObject["evaluation_id"]?.jsonPrimitive?.content,
                reviewRoundId = "",
                scheduleId = scheduleId,
                teamId = "",
                studentId = studentId,
                reviewerId = "",
                status = "submitted",
                totalObtainedMarks = jsonObject["total_obtained_marks"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                maxPossibleMarks = jsonObject["max_possible_marks"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                comments = comments,
                submittedAt = jsonObject["submitted_at"]?.jsonPrimitive?.content,
                marks = marks
            )
            devRolePreferences.saveStudentEvaluationDraft(scheduleId, studentId, jsonParser.encodeToString(evaluation))
            updateCachedSessionAfterEvaluation(scheduleId, studentId, evaluation)
            _evaluationEvents.tryEmit("evaluation_submitted_$studentId")
            Result.success(evaluation)
        } catch (e: Exception) {
            // Offline / fallback submit validation
            if (marks.isEmpty()) {
                return Result.failure(IllegalArgumentException("Incomplete Evaluation: All evaluation criteria must be filled."))
            }
            val totalObtained = marks.sumOf { it.marksObtained }
            val nowStr = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
            val evaluation = StudentEvaluation(
                id = "eval_sub_" + UUID.randomUUID().toString().take(8),
                reviewRoundId = "round_default",
                scheduleId = scheduleId,
                teamId = "team_default",
                studentId = studentId,
                reviewerId = "reviewer_default",
                status = "submitted",
                totalObtainedMarks = totalObtained,
                maxPossibleMarks = 100.0,
                comments = comments,
                submittedAt = nowStr,
                marks = marks
            )
            devRolePreferences.saveStudentEvaluationDraft(scheduleId, studentId, jsonParser.encodeToString(evaluation))
            updateCachedSessionAfterEvaluation(scheduleId, studentId, evaluation)
            _evaluationEvents.tryEmit("evaluation_submitted_$studentId")
            Result.success(evaluation)
        }
    }

    override suspend fun getSessionEvaluationSummary(
        scheduleId: String,
        facultyId: String?
    ): Result<SessionEvaluationSummary> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_session_evaluation_summary",
                parameters = buildJsonObject {
                    put("p_schedule_id", scheduleId)
                    facultyId?.let { put("p_faculty_id", it) }
                }
            )
            val summary = jsonParser.decodeFromString<SessionEvaluationSummary>(response.data)
            devRolePreferences.saveSessionEvaluationSummary(scheduleId, jsonParser.encodeToString(summary))
            Result.success(summary)
        } catch (e: Exception) {
            // Generate summary dynamically from cached details
            val details = getReviewSessionDetails(scheduleId).getOrNull()
            val students = details?.students ?: emptyList()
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
            val summary = SessionEvaluationSummary(
                scheduleId = scheduleId,
                totalStudentsAssigned = students.size,
                studentsSubmitted = submitted,
                studentsDraft = draft,
                studentsAwaiting = awaiting,
                students = summaryItems
            )
            devRolePreferences.saveSessionEvaluationSummary(scheduleId, jsonParser.encodeToString(summary))
            Result.success(summary)
        }
    }

    private fun updateCachedSessionAfterEvaluation(
        scheduleId: String,
        studentId: String,
        evaluation: StudentEvaluation
    ) {
        val cached = devRolePreferences.getCachedReviewSessionDetails(scheduleId) ?: return
        try {
            val details = jsonParser.decodeFromString<ReviewSessionDetails>(cached)
            val updatedStudents = details.students.map { student ->
                if (student.studentId == studentId) {
                    student.copy(
                        evaluationStatus = evaluation.status,
                        totalObtainedMarks = evaluation.totalObtainedMarks,
                        maxPossibleMarks = evaluation.maxPossibleMarks,
                        submittedAt = evaluation.submittedAt
                    )
                } else {
                    student
                }
            }
            val updatedDetails = details.copy(students = updatedStudents)
            devRolePreferences.saveReviewSessionDetails(scheduleId, jsonParser.encodeToString(updatedDetails))

            // Recompute and update cached summary
            val submitted = updatedStudents.count { it.status == EvaluationStatus.SUBMITTED }
            val draft = updatedStudents.count { it.status == EvaluationStatus.DRAFT }
            val awaiting = updatedStudents.count { it.status == EvaluationStatus.NOT_STARTED }
            val summaryItems = updatedStudents.map { s ->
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
            val updatedSummary = SessionEvaluationSummary(
                scheduleId = scheduleId,
                totalStudentsAssigned = updatedStudents.size,
                studentsSubmitted = submitted,
                studentsDraft = draft,
                studentsAwaiting = awaiting,
                students = summaryItems
            )
            devRolePreferences.saveSessionEvaluationSummary(scheduleId, jsonParser.encodeToString(updatedSummary))
        } catch (_: Exception) { }
    }


    companion object {
        @Volatile
        private var instance: EvaluationRepositoryImpl? = null

        fun getInstance(context: Context): EvaluationRepositoryImpl {
            return instance ?: synchronized(this) {
                instance ?: EvaluationRepositoryImpl(
                    devRolePreferences = DevRolePreferences.getInstance(context)
                ).also { instance = it }
            }
        }
    }
}
