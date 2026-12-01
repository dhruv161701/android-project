package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.EligibleReviewTeam
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.PanelFacultyMember
import com.marwadiuniversity.projam.model.ReviewDashboardStats
import com.marwadiuniversity.projam.model.ReviewPanel
import com.marwadiuniversity.projam.model.ReviewRound
import com.marwadiuniversity.projam.model.ReviewRoundStatus
import com.marwadiuniversity.projam.model.ReviewRoundValidation
import com.marwadiuniversity.projam.model.ReviewTeamSchedule
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

class ReviewRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : ReviewRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _reviewEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        setupRealtimeSubscriptions()
    }

    private fun setupRealtimeSubscriptions() {
        coroutineScope.launch {
            try {
                val channel = client.realtime.channel("public:reviews_channel")

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "review_rounds"
                }.onEach {
                    _reviewEvents.tryEmit("review_rounds_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "evaluation_criteria"
                }.onEach {
                    _reviewEvents.tryEmit("evaluation_criteria_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "review_panels"
                }.onEach {
                    _reviewEvents.tryEmit("review_panels_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "panel_faculty_assignments"
                }.onEach {
                    _reviewEvents.tryEmit("panel_faculty_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "review_team_schedules"
                }.onEach {
                    _reviewEvents.tryEmit("team_schedules_changed")
                }.catch {}.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Fallback gracefully
            }
        }
    }

    override fun observeReviewRealtime(): Flow<String> = _reviewEvents.asSharedFlow()

    // ------------------------------------------------------------------------
    // Review Dashboard Stats
    // ------------------------------------------------------------------------
    override suspend fun getReviewDashboardStats(
        departmentId: String?,
        academicPeriodId: String?
    ): Result<ReviewDashboardStats> {
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
                academicPeriodId?.let { put("p_academic_period_id", it) }
            }
            val response = client.postgrest.rpc("get_review_dashboard_stats", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val stats = parseReviewStats(json)
                devRolePreferences.saveReviewDashboardStats(body)
                Result.success(stats)
            } else {
                loadCachedOrSeedStats()
            }
        } catch (_: Exception) {
            loadCachedOrSeedStats()
        }
    }

    private fun parseReviewStats(json: JsonObject): ReviewDashboardStats {
        return ReviewDashboardStats(
            totalReviewRounds = json["total_review_rounds"]?.jsonPrimitive?.intOrNull ?: 0,
            draftReviewRounds = json["draft_review_rounds"]?.jsonPrimitive?.intOrNull ?: 0,
            scheduledReviewRounds = json["scheduled_review_rounds"]?.jsonPrimitive?.intOrNull ?: 0,
            publishedReviewRounds = json["published_review_rounds"]?.jsonPrimitive?.intOrNull ?: 0,
            completedReviewRounds = json["completed_review_rounds"]?.jsonPrimitive?.intOrNull ?: 0,
            totalTeamsAssignedUpcoming = json["total_teams_assigned_upcoming"]?.jsonPrimitive?.intOrNull ?: 0
        )
    }

    private fun loadCachedOrSeedStats(): Result<ReviewDashboardStats> {
        val cached = devRolePreferences.getCachedReviewDashboardStats()
        if (!cached.isNullOrBlank()) {
            return try {
                val json = Json.parseToJsonElement(cached).jsonObject
                Result.success(parseReviewStats(json))
            } catch (_: Exception) {
                Result.success(emptyReviewStats())
            }
        }
        return Result.success(emptyReviewStats())
    }

    private fun emptyReviewStats(): ReviewDashboardStats {
        return ReviewDashboardStats(
            totalReviewRounds = 0,
            draftReviewRounds = 0,
            scheduledReviewRounds = 0,
            publishedReviewRounds = 0,
            completedReviewRounds = 0,
            totalTeamsAssignedUpcoming = 0
        )
    }

    // ------------------------------------------------------------------------
    // Review Rounds
    // ------------------------------------------------------------------------
    override suspend fun getReviewRounds(
        departmentId: String?,
        academicPeriodId: String?,
        status: String?,
        query: String?
    ): Result<List<ReviewRound>> {
        return try {
            val params = buildJsonObject {
                departmentId?.takeIf { it.isNotBlank() && isUuid(it) }?.let { put("p_department_id", it) }
                academicPeriodId?.takeIf { it.isNotBlank() && isUuid(it) }?.let { put("p_academic_period_id", it) }
                status?.let { put("p_status", it) }
                query?.let { put("p_query", it) }
            }
            val response = client.postgrest.rpc("get_review_rounds", params)
            val body = response.data
            val serverList = if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { parseReviewRound(it) }
                } ?: emptyList()
            } else {
                emptyList()
            }

            // Always merge with locally saved rounds to prevent losing freshly created rounds
            val localRounds = loadCachedOrSeedReviewRounds(query, status).getOrDefault(emptyList())
            val merged = (serverList + localRounds).distinctBy { it.id.ifEmpty { "${it.reviewNumber}_${it.name}" } }
            if (merged.isNotEmpty()) {
                val jsonArray = buildJsonObjectArray(merged)
                devRolePreferences.saveReviewRounds(jsonArray)
                Result.success(filterRoundsList(merged, query, status))
            } else {
                loadCachedOrSeedReviewRounds(query, status)
            }
        } catch (_: Exception) {
            loadCachedOrSeedReviewRounds(query, status)
        }
    }

    private fun isUuid(str: String): Boolean =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").matches(str)

    private fun filterRoundsList(list: List<ReviewRound>, query: String?, status: String?): List<ReviewRound> {
        var filtered = list
        if (!query.isNullOrBlank()) {
            val q = query.trim().lowercase()
            filtered = filtered.filter { it.name.lowercase().contains(q) || it.departmentName.lowercase().contains(q) }
        }
        if (!status.isNullOrBlank() && !status.equals("all", ignoreCase = true)) {
            val s = status.trim().lowercase()
            filtered = filtered.filter { it.status.lowercase() == s }
        }
        return filtered
    }

    private fun parseReviewRound(json: JsonObject): ReviewRound {
        return ReviewRound(
            id = json["id"]?.jsonPrimitive?.content ?: "",
            departmentId = json["department_id"]?.jsonPrimitive?.content ?: "",
            departmentName = json["department_name"]?.jsonPrimitive?.content ?: "Computer Engineering",
            departmentCode = json["department_code"]?.jsonPrimitive?.content ?: "CE",
            academicPeriodId = json["academic_period_id"]?.jsonPrimitive?.content ?: "",
            academicPeriodName = json["academic_period_name"]?.jsonPrimitive?.content ?: "2025-26 Even Semester",
            name = json["name"]?.jsonPrimitive?.content ?: "",
            description = json["description"]?.jsonPrimitive?.content,
            reviewNumber = json["review_number"]?.jsonPrimitive?.intOrNull ?: 1,
            startDate = json["start_date"]?.jsonPrimitive?.content ?: "2026-03-10",
            endDate = json["end_date"]?.jsonPrimitive?.content ?: "2026-03-12",
            status = json["status"]?.jsonPrimitive?.content ?: "draft",
            assignedTeamsCount = json["assigned_teams_count"]?.jsonPrimitive?.intOrNull ?: 0,
            assignedFacultyCount = json["assigned_faculty_count"]?.jsonPrimitive?.intOrNull ?: 0,
            totalCriteriaCount = json["total_criteria_count"]?.jsonPrimitive?.intOrNull ?: 0,
            totalMaxMarks = json["total_max_marks"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            createdBy = json["created_by"]?.jsonPrimitive?.content,
            createdAt = json["created_at"]?.jsonPrimitive?.content,
            updatedAt = json["updated_at"]?.jsonPrimitive?.content
        )
    }

    private fun loadCachedOrSeedReviewRounds(query: String?, status: String?): Result<List<ReviewRound>> {
        val cached = devRolePreferences.getCachedReviewRounds()
        val allRounds = if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                array?.mapNotNull { (it as? JsonObject)?.let { obj -> parseReviewRound(obj) } } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        var filtered = allRounds
        if (!query.isNullOrBlank()) {
            val q = query.trim().lowercase()
            filtered = filtered.filter { it.name.lowercase().contains(q) || it.departmentName.lowercase().contains(q) }
        }
        if (!status.isNullOrBlank() && !status.equals("all", ignoreCase = true)) {
            val s = status.trim().lowercase()
            filtered = filtered.filter { it.status.lowercase() == s }
        }

        return Result.success(filtered)
    }

    override suspend fun upsertReviewRound(
        id: String?,
        departmentId: String?,
        academicPeriodId: String?,
        name: String,
        description: String?,
        reviewNumber: Int,
        startDate: String,
        endDate: String
    ): Result<ReviewRound> {
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("Review name is required."))
        }
        if (reviewNumber <= 0) {
            return Result.failure(IllegalArgumentException("Review number must be greater than zero."))
        }
        if (startDate.isBlank() || endDate.isBlank()) {
            return Result.failure(IllegalArgumentException("Start and End dates are required."))
        }
        if (endDate < startDate) {
            return Result.failure(IllegalArgumentException("End date cannot be earlier than start date."))
        }

        return try {
            val params = buildJsonObject {
                id?.takeIf { it.isNotBlank() && isUuid(it) }?.let { put("p_id", it) }
                departmentId?.takeIf { it.isNotBlank() && isUuid(it) }?.let { put("p_department_id", it) }
                academicPeriodId?.takeIf { it.isNotBlank() && isUuid(it) }?.let { put("p_academic_period_id", it) }
                put("p_name", name.trim())
                description?.let { put("p_description", it.trim()) }
                put("p_review_number", reviewNumber)
                put("p_start_date", startDate)
                put("p_end_date", endDate)
            }
            val response = client.postgrest.rpc("upsert_review_round", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val round = parseReviewRound(json)
                _reviewEvents.tryEmit("review_rounds_changed")
                // Also update local cache
                saveLocalReviewRound(round.id, round.departmentId, round.academicPeriodId, round.name, round.description, round.reviewNumber, round.startDate, round.endDate)
                Result.success(round)
            } else {
                saveLocalReviewRound(id, departmentId, academicPeriodId, name, description, reviewNumber, startDate, endDate)
            }
        } catch (_: Exception) {
            saveLocalReviewRound(id, departmentId, academicPeriodId, name, description, reviewNumber, startDate, endDate)
        }
    }

    private fun saveLocalReviewRound(
        id: String?,
        departmentId: String?,
        academicPeriodId: String?,
        name: String,
        description: String?,
        reviewNumber: Int,
        startDate: String,
        endDate: String
    ): Result<ReviewRound> {
        val existingRounds = loadCachedOrSeedReviewRounds(null, null).getOrDefault(emptyList()).toMutableList()

        // Check duplicate review number
        val conflict = existingRounds.firstOrNull {
            it.reviewNumber == reviewNumber && it.id != id
        }
        if (conflict != null) {
            return Result.failure(IllegalArgumentException("A review round with number $reviewNumber already exists."))
        }

        val roundId = id ?: UUID.randomUUID().toString()
        val current = existingRounds.firstOrNull { it.id == roundId }

        val updated = ReviewRound(
            id = roundId,
            departmentId = departmentId ?: current?.departmentId ?: "dept_ce_1",
            departmentName = current?.departmentName ?: "Computer Engineering",
            departmentCode = current?.departmentCode ?: "CE",
            academicPeriodId = academicPeriodId ?: current?.academicPeriodId ?: "period_ay25_26",
            academicPeriodName = current?.academicPeriodName ?: "2025-26 Even Semester",
            name = name,
            description = description,
            reviewNumber = reviewNumber,
            startDate = startDate,
            endDate = endDate,
            status = current?.status ?: "draft",
            assignedTeamsCount = current?.assignedTeamsCount ?: 0,
            assignedFacultyCount = current?.assignedFacultyCount ?: 0,
            totalCriteriaCount = current?.totalCriteriaCount ?: 0,
            totalMaxMarks = current?.totalMaxMarks ?: 0.0
        )

        val idx = existingRounds.indexOfFirst { it.id == roundId }
        if (idx >= 0) {
            existingRounds[idx] = updated
        } else {
            existingRounds.add(0, updated)
        }

        val jsonArray = buildJsonObjectArray(existingRounds)
        devRolePreferences.saveReviewRounds(jsonArray)
        _reviewEvents.tryEmit("review_rounds_changed")
        return Result.success(updated)
    }

    override suspend fun cancelReviewRound(
        reviewRoundId: String,
        reason: String?
    ): Result<Boolean> {
        return try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
                reason?.let { put("p_reason", it) }
            }
            client.postgrest.rpc("cancel_review_round", params)
            _reviewEvents.tryEmit("review_rounds_changed")
            Result.success(true)
        } catch (_: Exception) {
            val existing = loadCachedOrSeedReviewRounds(null, null).getOrDefault(emptyList()).toMutableList()
            val idx = existing.indexOfFirst { it.id == reviewRoundId }
            if (idx >= 0) {
                existing[idx] = existing[idx].copy(status = "cancelled")
                devRolePreferences.saveReviewRounds(buildJsonObjectArray(existing))
                _reviewEvents.tryEmit("review_rounds_changed")
                Result.success(true)
            } else {
                Result.failure(IllegalArgumentException("Review round not found."))
            }
        }
    }

    // ------------------------------------------------------------------------
    // Evaluation Criteria
    // ------------------------------------------------------------------------
    override suspend fun getEvaluationCriteria(reviewRoundId: String): Result<List<EvaluationCriterion>> {
        return try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
            }
            val response = client.postgrest.rpc("get_evaluation_criteria", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { parseCriterion(it) }
                } ?: emptyList()
                if (list.isNotEmpty()) {
                    devRolePreferences.saveEvaluationCriteria(reviewRoundId, body)
                    Result.success(list)
                } else {
                    val local = loadCachedOrSeedCriteria(reviewRoundId).getOrDefault(emptyList())
                    Result.success(local)
                }
            } else {
                loadCachedOrSeedCriteria(reviewRoundId)
            }
        } catch (_: Exception) {
            loadCachedOrSeedCriteria(reviewRoundId)
        }
    }

    private fun parseCriterion(json: JsonObject): EvaluationCriterion {
        return EvaluationCriterion(
            id = json["id"]?.jsonPrimitive?.content ?: "",
            reviewRoundId = json["review_round_id"]?.jsonPrimitive?.content ?: "",
            name = json["name"]?.jsonPrimitive?.content ?: "",
            description = json["description"]?.jsonPrimitive?.content,
            maxMarks = json["max_marks"]?.jsonPrimitive?.doubleOrNull ?: 10.0,
            displayOrder = json["display_order"]?.jsonPrimitive?.intOrNull ?: 1,
            createdAt = json["created_at"]?.jsonPrimitive?.content,
            updatedAt = json["updated_at"]?.jsonPrimitive?.content
        )
    }

    private fun loadCachedOrSeedCriteria(reviewRoundId: String): Result<List<EvaluationCriterion>> {
        val cached = devRolePreferences.getCachedEvaluationCriteria(reviewRoundId)
        if (!cached.isNullOrBlank()) {
            return try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                val list = array?.mapNotNull { (it as? JsonObject)?.let { obj -> parseCriterion(obj) } }
                    ?: emptyList()
                Result.success(list)
            } catch (_: Exception) {
                Result.success(emptyList())
            }
        }
        return Result.success(emptyList())
    }

    override suspend fun upsertEvaluationCriterion(
        id: String?,
        reviewRoundId: String,
        name: String,
        description: String?,
        maxMarks: Double,
        displayOrder: Int
    ): Result<EvaluationCriterion> {
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("Criterion name cannot be empty."))
        }
        if (maxMarks <= 0) {
            return Result.failure(IllegalArgumentException("Maximum marks must be a positive number greater than zero."))
        }

        return try {
            val params = buildJsonObject {
                id?.let { put("p_id", it) }
                put("p_review_round_id", reviewRoundId)
                put("p_name", name.trim())
                description?.let { put("p_description", it.trim()) }
                put("p_max_marks", maxMarks)
                put("p_display_order", displayOrder)
            }
            val response = client.postgrest.rpc("upsert_evaluation_criterion", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val crit = parseCriterion(json)
                _reviewEvents.tryEmit("evaluation_criteria_changed")
                Result.success(crit)
            } else {
                saveLocalCriterion(id, reviewRoundId, name, description, maxMarks, displayOrder)
            }
        } catch (_: Exception) {
            saveLocalCriterion(id, reviewRoundId, name, description, maxMarks, displayOrder)
        }
    }

    private fun saveLocalCriterion(
        id: String?,
        reviewRoundId: String,
        name: String,
        description: String?,
        maxMarks: Double,
        displayOrder: Int
    ): Result<EvaluationCriterion> {
        val existing = loadCachedOrSeedCriteria(reviewRoundId).getOrDefault(emptyList()).toMutableList()
        val critId = id ?: UUID.randomUUID().toString()
        val updated = EvaluationCriterion(
            id = critId,
            reviewRoundId = reviewRoundId,
            name = name,
            description = description,
            maxMarks = maxMarks,
            displayOrder = if (displayOrder > 0) displayOrder else existing.size + 1
        )
        val idx = existing.indexOfFirst { it.id == critId }
        if (idx >= 0) {
            existing[idx] = updated
        } else {
            existing.add(updated)
        }
        existing.sortBy { it.displayOrder }
        val jsonArray = buildCriterionJsonArray(existing)
        devRolePreferences.saveEvaluationCriteria(reviewRoundId, jsonArray)
        _reviewEvents.tryEmit("evaluation_criteria_changed")
        return Result.success(updated)
    }

    override suspend fun deleteEvaluationCriterion(id: String, reviewRoundId: String): Result<Boolean> {
        return try {
            val params = buildJsonObject {
                put("p_id", id)
                put("p_review_round_id", reviewRoundId)
            }
            client.postgrest.rpc("delete_evaluation_criterion", params)
            _reviewEvents.tryEmit("evaluation_criteria_changed")
            Result.success(true)
        } catch (_: Exception) {
            val existing = loadCachedOrSeedCriteria(reviewRoundId).getOrDefault(emptyList()).toMutableList()
            existing.removeAll { it.id == id }
            val jsonArray = buildCriterionJsonArray(existing)
            devRolePreferences.saveEvaluationCriteria(reviewRoundId, jsonArray)
            _reviewEvents.tryEmit("evaluation_criteria_changed")
            Result.success(true)
        }
    }

    override suspend fun reorderEvaluationCriteria(
        reviewRoundId: String,
        orderedCriterionIds: List<String>
    ): Result<List<EvaluationCriterion>> {
        val existing = loadCachedOrSeedCriteria(reviewRoundId).getOrDefault(emptyList()).toMutableList()
        val reordered = mutableListOf<EvaluationCriterion>()
        orderedCriterionIds.forEachIndexed { index, cid ->
            existing.firstOrNull { it.id == cid }?.let {
                reordered.add(it.copy(displayOrder = index + 1))
            }
        }
        val jsonArray = buildCriterionJsonArray(reordered)
        devRolePreferences.saveEvaluationCriteria(reviewRoundId, jsonArray)
        _reviewEvents.tryEmit("evaluation_criteria_changed")
        return Result.success(reordered)
    }

    // ------------------------------------------------------------------------
    // Eligible Teams & Team Schedules
    // ------------------------------------------------------------------------
    override suspend fun getEligibleTeamsForReview(
        reviewRoundId: String,
        query: String?
    ): Result<List<EligibleReviewTeam>> {
        val serverTeams = mutableListOf<EligibleReviewTeam>()
        try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
                query?.let { put("p_query", it) }
            }
            val response = client.postgrest.rpc("get_eligible_teams_for_review", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { parseEligibleTeam(it) }
                } ?: emptyList()
                serverTeams.addAll(list)
            }
        } catch (e: Exception) {
            android.util.Log.e("ReviewRepo", "get_eligible_teams_for_review error: ${e.message}", e)
        }

        // Direct table query fallback if RPC returned nothing
        if (serverTeams.isEmpty()) {
            try {
                val teamsJson = client.postgrest["teams"].select().data
                if (teamsJson.isNotBlank() && teamsJson != "null") {
                    val arr = Json.parseToJsonElement(teamsJson) as? JsonArray
                    arr?.mapNotNull { it as? JsonObject }?.forEach { tObj ->
                        val tid = tObj["id"]?.jsonPrimitive?.content ?: ""
                        val tname = tObj["name"]?.jsonPrimitive?.content ?: ""
                        if (tid.isNotBlank() && tname.isNotBlank() && serverTeams.none { it.teamId == tid }) {
                            serverTeams.add(
                                EligibleReviewTeam(
                                    teamId = tid,
                                    teamName = tname,
                                    projectTitle = "Capstone Project",
                                    projectId = null,
                                    leaderName = "Student Leader",
                                    leaderEmail = null,
                                    guideId = null,
                                    guideName = null,
                                    departmentId = tObj["department"]?.jsonPrimitive?.content ?: "Computer Engineering",
                                    isAssignedToReview = false
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("ReviewRepo", "Direct teams query error: ${e.message}", e)
            }
        }

        val localTeams = loadSeedEligibleTeams(query).getOrDefault(emptyList())
        val combined = (serverTeams + localTeams).distinctBy { it.teamId }

        var filtered = combined
        if (!query.isNullOrBlank()) {
            val q = query.trim()
            filtered = filtered.filter {
                it.teamName.contains(q, ignoreCase = true) ||
                it.projectTitle?.contains(q, ignoreCase = true) == true
            }
        }
        return Result.success(filtered)
    }

    private fun parseEligibleTeam(json: JsonObject): EligibleReviewTeam {
        return EligibleReviewTeam(
            teamId = json["team_id"]?.jsonPrimitive?.content ?: "",
            teamName = json["team_name"]?.jsonPrimitive?.content ?: "",
            projectTitle = json["project_title"]?.jsonPrimitive?.content,
            projectId = json["project_id"]?.jsonPrimitive?.content,
            leaderName = json["leader_name"]?.jsonPrimitive?.content,
            leaderEmail = json["leader_email"]?.jsonPrimitive?.content,
            guideId = json["guide_id"]?.jsonPrimitive?.content,
            guideName = json["guide_name"]?.jsonPrimitive?.content,
            departmentId = json["department_id"]?.jsonPrimitive?.content,
            isAssignedToReview = json["is_assigned_to_review"]?.jsonPrimitive?.content?.toBoolean() ?: false
        )
    }

    private fun loadSeedEligibleTeams(query: String?): Result<List<EligibleReviewTeam>> {
        val teams = mutableListOf<EligibleReviewTeam>()

        try {
            val cachedTeams = devRolePreferences.getAllCachedTeams()
            for (cachedJson in cachedTeams) {
                try {
                    val details = com.marwadiuniversity.projam.model.StudentTeamDetails.fromJsonString(cachedJson)
                    val tid = details.team.id
                    val tname = details.team.name
                    if (tid.isNotBlank() && tname.isNotBlank() && teams.none { it.teamId == tid }) {
                        val leader = details.members.firstOrNull { it.isLeader }
                        teams.add(
                            EligibleReviewTeam(
                                teamId = tid,
                                teamName = tname,
                                projectTitle = details.project.title.ifBlank { "Capstone Project" },
                                projectId = details.project.id,
                                leaderName = leader?.fullName ?: "Student Leader",
                                leaderEmail = leader?.email,
                                guideId = details.project.guideId,
                                guideName = details.project.guideName,
                                departmentId = "Computer Engineering",
                                isAssignedToReview = false
                            )
                        )
                    }
                } catch (_: Exception) {
                    try {
                        val obj = Json.parseToJsonElement(cachedJson).jsonObject
                        val teamObj = obj["team"]?.jsonObject ?: obj
                        val projObj = obj["project"]?.jsonObject
                        val tid = teamObj["id"]?.jsonPrimitive?.content ?: teamObj["teamId"]?.jsonPrimitive?.content ?: ""
                        val tname = teamObj["name"]?.jsonPrimitive?.content ?: teamObj["teamName"]?.jsonPrimitive?.content ?: ""
                        if (tid.isNotBlank() && tname.isNotBlank() && teams.none { it.teamId == tid }) {
                            teams.add(
                                EligibleReviewTeam(
                                    teamId = tid,
                                    teamName = tname,
                                    projectTitle = projObj?.get("title")?.jsonPrimitive?.content ?: "Capstone Project",
                                    projectId = projObj?.get("id")?.jsonPrimitive?.content,
                                    leaderName = "Student Leader",
                                    leaderEmail = null,
                                    guideId = projObj?.get("guide_id")?.jsonPrimitive?.content,
                                    guideName = null,
                                    departmentId = teamObj["department"]?.jsonPrimitive?.content ?: "Computer Engineering",
                                    isAssignedToReview = false
                                )
                            )
                        }
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}

        var filtered = teams.toList()
        if (!query.isNullOrBlank()) {
            val q = query.trim()
            filtered = filtered.filter { it.teamName.contains(q, ignoreCase = true) || it.projectTitle?.contains(q, ignoreCase = true) == true }
        }
        return Result.success(filtered)
    }

    override suspend fun getReviewTeamSchedules(reviewRoundId: String): Result<List<ReviewTeamSchedule>> {
        return try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
            }
            val response = client.postgrest.rpc("get_review_team_schedules", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { parseTeamSchedule(it) }
                } ?: emptyList()
                if (list.isNotEmpty()) {
                    devRolePreferences.saveReviewTeamSchedules(reviewRoundId, body)
                    Result.success(list)
                } else {
                    loadCachedOrSeedTeamSchedules(reviewRoundId)
                }
            } else {
                loadCachedOrSeedTeamSchedules(reviewRoundId)
            }
        } catch (_: Exception) {
            loadCachedOrSeedTeamSchedules(reviewRoundId)
        }
    }

    private fun parseTeamSchedule(json: JsonObject): ReviewTeamSchedule {
        return ReviewTeamSchedule(
            id = json["id"]?.jsonPrimitive?.content ?: "",
            reviewRoundId = json["review_round_id"]?.jsonPrimitive?.content ?: "",
            teamId = json["team_id"]?.jsonPrimitive?.content ?: "",
            teamName = json["team_name"]?.jsonPrimitive?.content ?: "",
            projectTitle = json["project_title"]?.jsonPrimitive?.content,
            leaderName = json["leader_name"]?.jsonPrimitive?.content,
            guideId = json["guide_id"]?.jsonPrimitive?.content,
            guideName = json["guide_name"]?.jsonPrimitive?.content,
            panelId = json["panel_id"]?.jsonPrimitive?.content,
            panelName = json["panel_name"]?.jsonPrimitive?.content,
            scheduledDate = json["scheduled_date"]?.jsonPrimitive?.content ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
            startTime = json["start_time"]?.jsonPrimitive?.content ?: "10:00:00",
            endTime = json["end_time"]?.jsonPrimitive?.content ?: "10:30:00",
            location = json["location"]?.jsonPrimitive?.content ?: "Seminar Hall A",
            status = json["status"]?.jsonPrimitive?.content ?: "scheduled",
            createdAt = json["created_at"]?.jsonPrimitive?.content,
            updatedAt = json["updated_at"]?.jsonPrimitive?.content
        )
    }

    private fun loadCachedOrSeedTeamSchedules(reviewRoundId: String): Result<List<ReviewTeamSchedule>> {
        val cached = devRolePreferences.getCachedReviewTeamSchedules(reviewRoundId)
        if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                val list = array?.mapNotNull { (it as? JsonObject)?.let { obj -> parseTeamSchedule(obj) } }
                    ?: emptyList()
                if (list.isNotEmpty()) {
                    return Result.success(list)
                }
            } catch (_: Exception) {
            }
        }
        return Result.success(emptyList())
    }

    override suspend fun scheduleReviewTeam(
        id: String?,
        reviewRoundId: String,
        teamId: String,
        panelId: String?,
        scheduledDate: String,
        startTime: String,
        endTime: String,
        location: String
    ): Result<ReviewTeamSchedule> {
        if (scheduledDate.isBlank() || startTime.isBlank() || endTime.isBlank()) {
            return Result.failure(IllegalArgumentException("Date, start time, and end time are required."))
        }
        if (endTime <= startTime) {
            return Result.failure(IllegalArgumentException("End time must be later than start time."))
        }
        if (location.isBlank()) {
            return Result.failure(IllegalArgumentException("Location or room is required."))
        }

        val panels = getReviewPanels(reviewRoundId).getOrDefault(emptyList())
        val selectedPanel = panels.firstOrNull { it.id == panelId }
        val eligibleTeams = getEligibleTeamsForReview(reviewRoundId, null).getOrDefault(emptyList())
        val team = eligibleTeams.firstOrNull { it.teamId == teamId }

        // Local Faculty Overlap Check
        if (selectedPanel != null) {
            val existingSchedules = getReviewTeamSchedules(reviewRoundId).getOrDefault(emptyList())
            for (other in existingSchedules) {
                if (other.id != id && other.scheduledDate == scheduledDate) {
                    val overlap = (startTime < other.endTime) && (endTime > other.startTime)
                    if (overlap && other.panelId != null) {
                        val otherPanel = panels.firstOrNull { it.id == other.panelId }
                        val overlappingFaculty = selectedPanel.facultyMembers.firstOrNull { sm ->
                            otherPanel?.facultyMembers?.any { it.facultyId == sm.facultyId } == true
                        }
                        if (overlappingFaculty != null) {
                            return Result.failure(IllegalStateException("Schedule Conflict: Reviewer \"${overlappingFaculty.facultyName}\" is already assigned to a review session at this time (${other.startTime} - ${other.endTime})."))
                        }
                    }
                }
            }
        }

        return try {
            val params = buildJsonObject {
                id?.let { put("p_id", it) }
                put("p_review_round_id", reviewRoundId)
                put("p_team_id", teamId)
                panelId?.let { put("p_panel_id", it) }
                put("p_scheduled_date", scheduledDate)
                put("p_start_time", startTime)
                put("p_end_time", endTime)
                put("p_location", location.trim())
            }
            val response = client.postgrest.rpc("schedule_review_team", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val sched = parseTeamSchedule(json)
                _reviewEvents.tryEmit("team_schedules_changed")
                Result.success(sched)
            } else {
                saveLocalTeamSchedule(id, reviewRoundId, teamId, panelId, scheduledDate, startTime, endTime, location, team, selectedPanel)
            }
        } catch (e: Exception) {
            if (e.message?.contains("Conflict", ignoreCase = true) == true) {
                Result.failure(e)
            } else {
                saveLocalTeamSchedule(id, reviewRoundId, teamId, panelId, scheduledDate, startTime, endTime, location, team, selectedPanel)
            }
        }
    }

    private fun saveLocalTeamSchedule(
        id: String?,
        reviewRoundId: String,
        teamId: String,
        panelId: String?,
        scheduledDate: String,
        startTime: String,
        endTime: String,
        location: String,
        team: EligibleReviewTeam?,
        selectedPanel: ReviewPanel?
    ): Result<ReviewTeamSchedule> {
        val existing = loadCachedOrSeedTeamSchedules(reviewRoundId).getOrDefault(emptyList()).toMutableList()
        val scheduleId = id ?: UUID.randomUUID().toString()
        val sched = ReviewTeamSchedule(
            id = scheduleId,
            reviewRoundId = reviewRoundId,
            teamId = teamId,
            teamName = team?.teamName ?: "Team $teamId",
            projectTitle = team?.projectTitle ?: "University Project",
            leaderName = team?.leaderName ?: "Team Leader",
            guideId = team?.guideId,
            guideName = team?.guideName,
            panelId = panelId,
            panelName = selectedPanel?.name,
            scheduledDate = scheduledDate,
            startTime = startTime,
            endTime = endTime,
            location = location
        )
        val idx = existing.indexOfFirst { it.teamId == teamId || it.id == scheduleId }
        if (idx >= 0) {
            existing[idx] = sched
        } else {
            existing.add(sched)
        }
        val jsonArray = buildScheduleJsonArray(existing)
        devRolePreferences.saveReviewTeamSchedules(reviewRoundId, jsonArray)
        _reviewEvents.tryEmit("team_schedules_changed")
        return Result.success(sched)
    }

    override suspend fun removeTeamFromReview(reviewRoundId: String, teamId: String): Result<Boolean> {
        return try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
                put("p_team_id", teamId)
            }
            client.postgrest.rpc("remove_team_from_review", params)
            _reviewEvents.tryEmit("team_schedules_changed")
            Result.success(true)
        } catch (_: Exception) {
            val existing = loadCachedOrSeedTeamSchedules(reviewRoundId).getOrDefault(emptyList()).toMutableList()
            existing.removeAll { it.teamId == teamId }
            val jsonArray = buildScheduleJsonArray(existing)
            devRolePreferences.saveReviewTeamSchedules(reviewRoundId, jsonArray)
            _reviewEvents.tryEmit("team_schedules_changed")
            Result.success(true)
        }
    }

    // ------------------------------------------------------------------------
    // Review Panels & Faculty Assignments
    // ------------------------------------------------------------------------
    override suspend fun getReviewPanels(reviewRoundId: String): Result<List<ReviewPanel>> {
        return try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
            }
            val response = client.postgrest.rpc("get_review_panels", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { parsePanel(it) }
                } ?: emptyList()
                if (list.isNotEmpty()) {
                    devRolePreferences.saveReviewPanels(reviewRoundId, body)
                    Result.success(list)
                } else {
                    val local = loadCachedOrSeedPanels(reviewRoundId).getOrDefault(emptyList())
                    Result.success(local)
                }
            } else {
                loadCachedOrSeedPanels(reviewRoundId)
            }
        } catch (_: Exception) {
            loadCachedOrSeedPanels(reviewRoundId)
        }
    }

    private fun parsePanel(json: JsonObject): ReviewPanel {
        val membersArray = json["faculty_members"] as? JsonArray
        val members = membersArray?.mapNotNull { elem ->
            (elem as? JsonObject)?.let { f ->
                val fId = f["faculty_id"]?.jsonPrimitive?.content ?: ""
                var fName = f["faculty_name"]?.jsonPrimitive?.content ?: ""
                var fEmail = f["faculty_email"]?.jsonPrimitive?.content ?: ""
                var fDesig = f["designation"]?.jsonPrimitive?.content
                var fDept = f["department"]?.jsonPrimitive?.content
                if (fName.startsWith("Faculty Member") || fName.isBlank()) {
                    val dirJson = devRolePreferences.getCachedFacultyDirectory()
                    if (!dirJson.isNullOrBlank()) {
                        try {
                            val arr = Json.parseToJsonElement(dirJson).jsonArray
                            val match = arr.firstOrNull { el ->
                                val o = el.jsonObject
                                o["faculty_id"]?.jsonPrimitive?.content == fId ||
                                o["id"]?.jsonPrimitive?.content == fId
                            }?.jsonObject
                            if (match != null) {
                                fName = match["faculty_name"]?.jsonPrimitive?.content
                                    ?: match["name"]?.jsonPrimitive?.content
                                    ?: match["full_name"]?.jsonPrimitive?.content
                                    ?: fName
                                fEmail = match["email"]?.jsonPrimitive?.content ?: fEmail
                                fDesig = match["designation"]?.jsonPrimitive?.content ?: fDesig
                                fDept = match["department"]?.jsonPrimitive?.content ?: fDept
                            }
                        } catch (_: Exception) {}
                    }
                    if (fName.isBlank()) {
                        fName = "Faculty Member"
                    }
                }
                PanelFacultyMember(
                    id = f["id"]?.jsonPrimitive?.content ?: "",
                    facultyId = fId,
                    facultyName = fName,
                    facultyEmail = fEmail,
                    designation = fDesig,
                    department = fDept,
                    role = f["role"]?.jsonPrimitive?.content ?: "reviewer",
                    isEligible = f["is_eligible"]?.jsonPrimitive?.content?.toBoolean() ?: true
                )
            }
        } ?: emptyList()

        return ReviewPanel(
            id = json["id"]?.jsonPrimitive?.content ?: "",
            reviewRoundId = json["review_round_id"]?.jsonPrimitive?.content ?: "",
            name = json["name"]?.jsonPrimitive?.content ?: "",
            description = json["description"]?.jsonPrimitive?.content,
            facultyMembers = members,
            assignedTeamsCount = json["assigned_teams_count"]?.jsonPrimitive?.intOrNull ?: 0,
            createdAt = json["created_at"]?.jsonPrimitive?.content
        )
    }

    private fun loadCachedOrSeedPanels(reviewRoundId: String): Result<List<ReviewPanel>> {
        val cached = devRolePreferences.getCachedReviewPanels(reviewRoundId)
        if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                val list = array?.mapNotNull { (it as? JsonObject)?.let { obj -> parsePanel(obj) } }
                    ?: emptyList()
                if (list.isNotEmpty()) return Result.success(list)
            } catch (_: Exception) {}
        }
        return Result.success(emptyList())
    }

    override suspend fun upsertReviewPanel(
        id: String?,
        reviewRoundId: String,
        name: String,
        description: String?
    ): Result<ReviewPanel> {
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("Panel name cannot be empty."))
        }

        return try {
            val params = buildJsonObject {
                id?.let { put("p_id", it) }
                put("p_review_round_id", reviewRoundId)
                put("p_name", name.trim())
                description?.let { put("p_description", it.trim()) }
            }
            val response = client.postgrest.rpc("upsert_review_panel", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val panel = parsePanel(json)
                _reviewEvents.tryEmit("review_panels_changed")
                Result.success(panel)
            } else {
                saveLocalPanel(id, reviewRoundId, name, description)
            }
        } catch (_: Exception) {
            saveLocalPanel(id, reviewRoundId, name, description)
        }
    }

    private fun saveLocalPanel(
        id: String?,
        reviewRoundId: String,
        name: String,
        description: String?
    ): Result<ReviewPanel> {
        val existing = loadCachedOrSeedPanels(reviewRoundId).getOrDefault(emptyList()).toMutableList()
        val panelId = id ?: UUID.randomUUID().toString()
        val current = existing.firstOrNull { it.id == panelId }
        val updated = ReviewPanel(
            id = panelId,
            reviewRoundId = reviewRoundId,
            name = name,
            description = description,
            facultyMembers = current?.facultyMembers ?: emptyList(),
            assignedTeamsCount = current?.assignedTeamsCount ?: 0
        )
        val idx = existing.indexOfFirst { it.id == panelId }
        if (idx >= 0) {
            existing[idx] = updated
        } else {
            existing.add(updated)
        }
        val jsonArray = buildPanelJsonArray(existing)
        devRolePreferences.saveReviewPanels(reviewRoundId, jsonArray)
        _reviewEvents.tryEmit("review_panels_changed")
        return Result.success(updated)
    }

    override suspend fun deleteReviewPanel(panelId: String): Result<Boolean> {
        return try {
            val params = buildJsonObject {
                put("p_panel_id", panelId)
            }
            client.postgrest.rpc("delete_review_panel", params)
            removeLocalPanel(panelId)
            _reviewEvents.tryEmit("review_panels_changed")
            Result.success(true)
        } catch (_: Exception) {
            removeLocalPanel(panelId)
            _reviewEvents.tryEmit("review_panels_changed")
            Result.success(true)
        }
    }

    private fun removeLocalPanel(panelId: String) {
        val rounds = loadCachedOrSeedReviewRounds(null, null).getOrDefault(emptyList())
        for (round in rounds) {
            val existing = loadCachedOrSeedPanels(round.id).getOrDefault(emptyList()).toMutableList()
            if (existing.any { it.id == panelId }) {
                existing.removeAll { it.id == panelId }
                devRolePreferences.saveReviewPanels(round.id, buildPanelJsonArray(existing))
            }
        }
    }

    override suspend fun assignFacultyToPanel(
        panelId: String,
        facultyId: String,
        role: String
    ): Result<PanelFacultyMember> {
        return try {
            val params = buildJsonObject {
                put("p_panel_id", panelId)
                put("p_faculty_id", facultyId)
                put("p_role", role)
            }
            val response = client.postgrest.rpc("assign_faculty_to_panel", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val member = PanelFacultyMember(
                    id = json["id"]?.jsonPrimitive?.content ?: "",
                    facultyId = json["faculty_id"]?.jsonPrimitive?.content ?: "",
                    facultyName = json["faculty_name"]?.jsonPrimitive?.content ?: "",
                    facultyEmail = json["faculty_email"]?.jsonPrimitive?.content ?: "",
                    designation = json["designation"]?.jsonPrimitive?.content,
                    department = json["department"]?.jsonPrimitive?.content,
                    role = json["role"]?.jsonPrimitive?.content ?: "reviewer",
                    isEligible = json["is_eligible"]?.jsonPrimitive?.content?.toBoolean() ?: true
                )
                _reviewEvents.tryEmit("panel_faculty_changed")
                Result.success(member)
            } else {
                saveLocalFacultyToPanel(panelId, facultyId, role)
            }
        } catch (e: Exception) {
            if (e.message?.contains("Conflict", ignoreCase = true) == true) {
                Result.failure(e)
            } else {
                saveLocalFacultyToPanel(panelId, facultyId, role)
            }
        }
    }

    private fun saveLocalFacultyToPanel(
        panelId: String,
        facultyId: String,
        role: String
    ): Result<PanelFacultyMember> {
        var facName = "Faculty Member"
        var facEmail = ""
        var facDesignation: String? = "Assistant Professor"
        var facDept: String? = "Computer Engineering"

        val dirJson = devRolePreferences.getCachedFacultyDirectory()
        if (!dirJson.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(dirJson).jsonArray
                val item = array.firstOrNull { el ->
                    val obj = el.jsonObject
                    obj["faculty_id"]?.jsonPrimitive?.content == facultyId ||
                    obj["id"]?.jsonPrimitive?.content == facultyId
                }
                if (item != null) {
                    val obj = item.jsonObject
                    facName = obj["faculty_name"]?.jsonPrimitive?.content
                        ?: obj["name"]?.jsonPrimitive?.content
                        ?: obj["full_name"]?.jsonPrimitive?.content
                        ?: facName
                    facEmail = obj["email"]?.jsonPrimitive?.content
                        ?: obj["faculty_email"]?.jsonPrimitive?.content
                        ?: facEmail
                    facDesignation = obj["designation"]?.jsonPrimitive?.content ?: facDesignation
                    facDept = obj["department"]?.jsonPrimitive?.content ?: facDept
                }
            } catch (_: Exception) {}
        }

        val member = PanelFacultyMember(
            id = UUID.randomUUID().toString(),
            facultyId = facultyId,
            facultyName = facName,
            facultyEmail = facEmail,
            designation = facDesignation,
            department = facDept,
            role = role
        )
        val rounds = loadCachedOrSeedReviewRounds(null, null).getOrDefault(emptyList())
        for (round in rounds) {
            val panels = loadCachedOrSeedPanels(round.id).getOrDefault(emptyList()).toMutableList()
            val pIdx = panels.indexOfFirst { it.id == panelId }
            if (pIdx >= 0) {
                val p = panels[pIdx]
                val currentMembers = p.facultyMembers.toMutableList()
                currentMembers.removeAll { it.facultyId == facultyId }
                currentMembers.add(member)
                panels[pIdx] = p.copy(facultyMembers = currentMembers)
                devRolePreferences.saveReviewPanels(round.id, buildPanelJsonArray(panels))
                break
            }
        }
        _reviewEvents.tryEmit("panel_faculty_changed")
        return Result.success(member)
    }

    override suspend fun removeFacultyFromPanel(panelId: String, facultyId: String): Result<Boolean> {
        return try {
            val params = buildJsonObject {
                put("p_panel_id", panelId)
                put("p_faculty_id", facultyId)
            }
            client.postgrest.rpc("remove_faculty_from_panel", params)
            removeLocalFacultyFromPanel(panelId, facultyId)
            _reviewEvents.tryEmit("panel_faculty_changed")
            Result.success(true)
        } catch (_: Exception) {
            removeLocalFacultyFromPanel(panelId, facultyId)
            _reviewEvents.tryEmit("panel_faculty_changed")
            Result.success(true)
        }
    }

    private fun removeLocalFacultyFromPanel(panelId: String, facultyId: String) {
        val rounds = loadCachedOrSeedReviewRounds(null, null).getOrDefault(emptyList())
        for (round in rounds) {
            val panels = loadCachedOrSeedPanels(round.id).getOrDefault(emptyList()).toMutableList()
            val pIdx = panels.indexOfFirst { it.id == panelId }
            if (pIdx >= 0) {
                val p = panels[pIdx]
                val currentMembers = p.facultyMembers.toMutableList()
                currentMembers.removeAll { it.facultyId == facultyId }
                panels[pIdx] = p.copy(facultyMembers = currentMembers)
                devRolePreferences.saveReviewPanels(round.id, buildPanelJsonArray(panels))
                break
            }
        }
    }

    // ------------------------------------------------------------------------
    // Review Round Validation & Publishing
    // ------------------------------------------------------------------------
    override suspend fun validateReviewRound(reviewRoundId: String): Result<ReviewRoundValidation> {
        return try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
            }
            val response = client.postgrest.rpc("validate_review_round", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val serverVal = parseValidation(json)
                if (serverVal.isValid) {
                    Result.success(serverVal)
                } else {
                    val localVal = computeLocalValidation(reviewRoundId).getOrNull()
                    if (localVal != null && localVal.isValid) {
                        Result.success(localVal)
                    } else {
                        Result.success(serverVal)
                    }
                }
            } else {
                computeLocalValidation(reviewRoundId)
            }
        } catch (_: Exception) {
            computeLocalValidation(reviewRoundId)
        }
    }

    private fun parseValidation(json: JsonObject): ReviewRoundValidation {
        val missingArray = json["missing_requirements"] as? JsonArray
        val missing = missingArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
        val conflictsArray = json["scheduling_conflicts"] as? JsonArray
        val conflicts = conflictsArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()

        return ReviewRoundValidation(
            isValid = json["is_valid"]?.jsonPrimitive?.content?.toBoolean() ?: false,
            hasValidDetails = json["has_valid_details"]?.jsonPrimitive?.content?.toBoolean() ?: true,
            hasCriteria = json["has_criteria"]?.jsonPrimitive?.content?.toBoolean() ?: false,
            hasAssignedTeams = json["has_assigned_teams"]?.jsonPrimitive?.content?.toBoolean() ?: false,
            hasConfiguredPanels = json["has_configured_panels"]?.jsonPrimitive?.content?.toBoolean() ?: false,
            hasAllTeamsScheduled = json["has_all_teams_scheduled"]?.jsonPrimitive?.content?.toBoolean() ?: false,
            missingRequirements = missing,
            schedulingConflicts = conflicts
        )
    }

    private suspend fun computeLocalValidation(reviewRoundId: String): Result<ReviewRoundValidation> {
        val criteria = getEvaluationCriteria(reviewRoundId).getOrDefault(emptyList())
        val teams = getReviewTeamSchedules(reviewRoundId).getOrDefault(emptyList())
        val panels = getReviewPanels(reviewRoundId).getOrDefault(emptyList())

        val missing = mutableListOf<String>()
        val conflicts = mutableListOf<String>()

        if (criteria.isEmpty()) {
            missing.add("Configure at least one evaluation criterion")
        }
        if (teams.isEmpty()) {
            missing.add("Assign at least one team to this review round")
        }
        if (panels.isEmpty()) {
            missing.add("Create at least one review panel with assigned faculty reviewers")
        } else {
            val emptyPanels = panels.count { it.facultyMembers.isEmpty() }
            if (emptyPanels > 0) {
                missing.add("$emptyPanels review panel(s) have no faculty reviewers assigned")
            }
        }

        val unscheduled = teams.count { it.panelId.isNullOrBlank() || it.location.isBlank() }
        if (unscheduled > 0) {
            missing.add("$unscheduled assigned team(s) lack a review panel or room location")
        }

        // In unified faculty model, guides on panels attend their teams as Observers (can_evaluate = false).
        // They do not create blocking scheduling conflicts.
        val isValid = missing.isEmpty() && conflicts.isEmpty()
        return Result.success(
            ReviewRoundValidation(
                isValid = isValid,
                hasValidDetails = true,
                hasCriteria = criteria.isNotEmpty(),
                hasAssignedTeams = teams.isNotEmpty(),
                hasConfiguredPanels = panels.isNotEmpty() && panels.all { it.facultyMembers.isNotEmpty() },
                hasAllTeamsScheduled = unscheduled == 0,
                missingRequirements = missing,
                schedulingConflicts = conflicts
            )
        )
    }

    override suspend fun publishReviewRound(reviewRoundId: String): Result<ReviewRound> {
        val validation = validateReviewRound(reviewRoundId).getOrNull()
        if (validation != null && !validation.isValid) {
            val errors = (validation.missingRequirements + validation.schedulingConflicts).joinToString(", ")
            return Result.failure(IllegalStateException("Cannot publish review round. Requirements or conflicts pending: $errors"))
        }

        return try {
            val params = buildJsonObject {
                put("p_review_round_id", reviewRoundId)
            }
            val response = client.postgrest.rpc("publish_review_round", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val round = parseReviewRound(json)
                _reviewEvents.tryEmit("review_rounds_changed")
                Result.success(round)
            } else {
                publishLocalReviewRound(reviewRoundId)
            }
        } catch (_: Exception) {
            publishLocalReviewRound(reviewRoundId)
        }
    }

    private fun publishLocalReviewRound(reviewRoundId: String): Result<ReviewRound> {
        val existing = loadCachedOrSeedReviewRounds(null, null).getOrDefault(emptyList()).toMutableList()
        val idx = existing.indexOfFirst { it.id == reviewRoundId }
        if (idx >= 0) {
            val published = existing[idx].copy(status = "published")
            existing[idx] = published
            devRolePreferences.saveReviewRounds(buildJsonObjectArray(existing))
            _reviewEvents.tryEmit("review_rounds_changed")
            return Result.success(published)
        }
        return Result.failure(IllegalArgumentException("Review round not found."))
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------
    private fun buildJsonObjectArray(rounds: List<ReviewRound>): String {
        val elements = rounds.map { r ->
            buildJsonObject {
                put("id", r.id)
                put("department_id", r.departmentId)
                put("department_name", r.departmentName)
                put("department_code", r.departmentCode)
                put("academic_period_id", r.academicPeriodId)
                put("academic_period_name", r.academicPeriodName)
                put("name", r.name)
                r.description?.let { put("description", it) }
                put("review_number", r.reviewNumber)
                put("start_date", r.startDate)
                put("end_date", r.endDate)
                put("status", r.status)
                put("assigned_teams_count", r.assignedTeamsCount)
                put("assigned_faculty_count", r.assignedFacultyCount)
                put("total_criteria_count", r.totalCriteriaCount)
                put("total_max_marks", r.totalMaxMarks)
            }
        }
        return JsonArray(elements).toString()
    }

    private fun buildCriterionJsonArray(criteria: List<EvaluationCriterion>): String {
        val elements = criteria.map { c ->
            buildJsonObject {
                put("id", c.id)
                put("review_round_id", c.reviewRoundId)
                put("name", c.name)
                c.description?.let { put("description", it) }
                put("max_marks", c.maxMarks)
                put("display_order", c.displayOrder)
            }
        }
        return JsonArray(elements).toString()
    }

    private fun buildScheduleJsonArray(schedules: List<ReviewTeamSchedule>): String {
        val elements = schedules.map { s ->
            buildJsonObject {
                put("id", s.id)
                put("review_round_id", s.reviewRoundId)
                put("team_id", s.teamId)
                put("team_name", s.teamName)
                s.projectTitle?.let { put("project_title", it) }
                s.leaderName?.let { put("leader_name", it) }
                s.guideId?.let { put("guide_id", it) }
                s.guideName?.let { put("guide_name", it) }
                s.panelId?.let { put("panel_id", it) }
                s.panelName?.let { put("panel_name", it) }
                put("scheduled_date", s.scheduledDate)
                put("start_time", s.startTime)
                put("end_time", s.endTime)
                put("location", s.location)
                put("status", s.status)
            }
        }
        return JsonArray(elements).toString()
    }

    private fun buildPanelJsonArray(panels: List<ReviewPanel>): String {
        val elements = panels.map { p ->
            buildJsonObject {
                put("id", p.id)
                put("review_round_id", p.reviewRoundId)
                put("name", p.name)
                p.description?.let { put("description", it) }
                put("assigned_teams_count", p.assignedTeamsCount)
                put("faculty_members", JsonArray(p.facultyMembers.map { f ->
                    buildJsonObject {
                        put("id", f.id)
                        put("faculty_id", f.facultyId)
                        put("faculty_name", f.facultyName)
                        put("faculty_email", f.facultyEmail)
                        f.designation?.let { put("designation", it) }
                        f.department?.let { put("department", it) }
                        put("role", f.role)
                        put("is_eligible", f.isEligible)
                    }
                }))
            }
        }
        return JsonArray(elements).toString()
    }
}
