package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.CriterionAverageItem
import com.marwadiuniversity.projam.model.EvaluationMonitoringResponse
import com.marwadiuniversity.projam.model.EvaluationOverallProgress
import com.marwadiuniversity.projam.model.HodResultDashboardStats
import com.marwadiuniversity.projam.model.HodResultRoundItem
import com.marwadiuniversity.projam.model.ResultStatus
import com.marwadiuniversity.projam.model.ReviewerCriterionMark
import com.marwadiuniversity.projam.model.ReviewerEvaluationProgress
import com.marwadiuniversity.projam.model.ReviewerSubmissionItem
import com.marwadiuniversity.projam.model.StudentPublishedCriterion
import com.marwadiuniversity.projam.model.StudentPublishedResultDetail
import com.marwadiuniversity.projam.model.StudentPublishedResultItem
import com.marwadiuniversity.projam.model.StudentVerificationDetail
import com.marwadiuniversity.projam.model.StudentVerificationItem
import com.marwadiuniversity.projam.model.TeamEvaluationProgress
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class ResultRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : ResultRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _resultEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        setupRealtimeSubscriptions()
    }

    private fun setupRealtimeSubscriptions() {
        coroutineScope.launch {
            try {
                val channel = client.realtime.channel("public:results_channel")
                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "student_result_snapshots"
                }.onEach {
                    _resultEvents.tryEmit("student_result_snapshots_changed")
                }.catch { }.launchIn(coroutineScope)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "review_rounds"
                }.onEach {
                    _resultEvents.tryEmit("review_rounds_changed")
                }.catch { }.launchIn(coroutineScope)

                channel.subscribe()
            } catch (_: Exception) {
                // Offline or realtime connection drop
            }
        }
    }

    override fun observeResultUpdates(): Flow<String> = _resultEvents.asSharedFlow()

    override suspend fun getHodResultDashboardStats(departmentId: String?): Result<HodResultDashboardStats> {
        try {
            val response = client.postgrest.rpc(
                function = "get_hod_result_dashboard_stats",
                parameters = buildJsonObject {
                    departmentId?.let { put("p_department_id", it) }
                }
            )
            val stats = jsonParser.decodeFromString<HodResultDashboardStats>(response.data)
            devRolePreferences.saveHodResultDashboardStats(jsonParser.encodeToString(stats))
            return Result.success(stats)
        } catch (_: Exception) { }

        val cached = devRolePreferences.getCachedHodResultDashboardStats()
        if (cached != null) {
            try {
                val stats = jsonParser.decodeFromString<HodResultDashboardStats>(cached)
                return Result.success(stats)
            } catch (_: Exception) { }
        }

        return Result.success(
            HodResultDashboardStats(
                totalReviewRounds = 0,
                awaitingEvaluation = 0,
                readyForVerification = 0,
                awaitingPublication = 0,
                publishedReviews = 0,
                totalStudentsWithPublishedResults = 0
            )
        )
    }

    override suspend fun getHodResultRounds(
        departmentId: String?,
        periodId: String?,
        statusFilter: String?,
        searchQuery: String?
    ): Result<List<HodResultRoundItem>> {
        try {
            val response = client.postgrest.rpc(
                function = "get_hod_result_rounds",
                parameters = buildJsonObject {
                    departmentId?.let { put("p_department_id", it) }
                    periodId?.let { put("p_period_id", it) }
                    statusFilter?.let { put("p_status_filter", it) }
                    searchQuery?.let { put("p_search_query", it) }
                }
            )
            val list = jsonParser.decodeFromString<List<HodResultRoundItem>>(response.data)
            devRolePreferences.saveHodResultRounds(jsonParser.encodeToString(list))
            var filtered = list
            if (!statusFilter.isNullOrBlank() && statusFilter != "ALL") {
                filtered = filtered.filter { it.resultStatus.equals(statusFilter, ignoreCase = true) }
            }
            if (!searchQuery.isNullOrBlank()) {
                filtered = filtered.filter {
                    it.name.contains(searchQuery, ignoreCase = true) ||
                    it.departmentName?.contains(searchQuery, ignoreCase = true) == true
                }
            }
            return Result.success(filtered)
        } catch (_: Exception) { }

        val cached = devRolePreferences.getCachedHodResultRounds()
        if (cached != null) {
            try {
                val list = jsonParser.decodeFromString<List<HodResultRoundItem>>(cached)
                var filtered = list
                if (!statusFilter.isNullOrBlank() && statusFilter != "ALL") {
                    filtered = filtered.filter { it.resultStatus.equals(statusFilter, ignoreCase = true) }
                }
                if (!searchQuery.isNullOrBlank()) {
                    filtered = filtered.filter {
                        it.name.contains(searchQuery, ignoreCase = true) ||
                        it.departmentName?.contains(searchQuery, ignoreCase = true) == true
                    }
                }
                return Result.success(filtered)
            } catch (_: Exception) { }
        }

        return Result.success(emptyList())
    }

    override suspend fun getRoundEvaluationMonitoring(roundId: String): Result<EvaluationMonitoringResponse> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_round_evaluation_monitoring",
                parameters = buildJsonObject {
                    put("p_round_id", roundId)
                }
            )
            val result = jsonParser.decodeFromString<EvaluationMonitoringResponse>(response.data)
            devRolePreferences.saveEvaluationMonitoring(roundId, jsonParser.encodeToString(result))
            Result.success(result)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedEvaluationMonitoring(roundId)
            if (cached != null) {
                try {
                    return Result.success(jsonParser.decodeFromString(cached))
                } catch (_: Exception) { }
            }
            Result.failure(e)
        }
    }

    override suspend fun getRoundStudentResultsForVerification(
        roundId: String,
        searchQuery: String?
    ): Result<List<StudentVerificationItem>> {
        try {
            val response = client.postgrest.rpc(
                function = "get_round_student_results_for_verification",
                parameters = buildJsonObject {
                    put("p_round_id", roundId)
                    searchQuery?.let { put("p_search_query", it) }
                }
            )
            val list = jsonParser.decodeFromString<List<StudentVerificationItem>>(response.data)
            devRolePreferences.saveStudentVerificationItems(roundId, jsonParser.encodeToString(list))
            var filtered = list
            if (!searchQuery.isNullOrBlank()) {
                filtered = filtered.filter {
                    it.studentName.contains(searchQuery, ignoreCase = true) ||
                    it.teamName.contains(searchQuery, ignoreCase = true)
                }
            }
            return Result.success(filtered)
        } catch (_: Exception) { }

        val cached = devRolePreferences.getCachedStudentVerificationItems(roundId)
        if (cached != null) {
            try {
                val list = jsonParser.decodeFromString<List<StudentVerificationItem>>(cached)
                var filtered = list
                if (!searchQuery.isNullOrBlank()) {
                    filtered = filtered.filter {
                        it.studentName.contains(searchQuery, ignoreCase = true) ||
                        it.teamName.contains(searchQuery, ignoreCase = true)
                    }
                }
                return Result.success(filtered)
            } catch (_: Exception) { }
        }

        return Result.success(emptyList())
    }

    override suspend fun getStudentResultVerificationDetail(
        roundId: String,
        studentId: String
    ): Result<StudentVerificationDetail> {
        try {
            val response = client.postgrest.rpc(
                function = "get_student_result_verification_detail",
                parameters = buildJsonObject {
                    put("p_round_id", roundId)
                    put("p_student_id", studentId)
                }
            )
            val detail = jsonParser.decodeFromString<StudentVerificationDetail>(response.data)
            devRolePreferences.saveStudentVerificationDetail(roundId, studentId, jsonParser.encodeToString(detail))
            return Result.success(detail)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedStudentVerificationDetail(roundId, studentId)
            if (cached != null) {
                try {
                    return Result.success(jsonParser.decodeFromString(cached))
                } catch (_: Exception) { }
            }
            return Result.failure(e)
        }
    }

    override suspend fun finalizeReviewRoundResults(
        roundId: String,
        hodId: String?
    ): Result<Map<String, Any?>> {
        val result = mutableMapOf<String, Any?>("status" to "finalized", "round_id" to roundId)
        try {
            val response = client.postgrest.rpc(
                function = "finalize_review_round_results",
                parameters = buildJsonObject {
                    put("p_round_id", roundId)
                    hodId?.let { put("p_hod_id", it) }
                }
            )
            val obj = jsonParser.decodeFromString<JsonObject>(response.data)
            obj.forEach { (k, v) ->
                result[k] = v.jsonPrimitive.content
            }
        } catch (_: Exception) { }

        updateCachedRoundStatus(roundId, ResultStatus.FINALIZED)
        _resultEvents.tryEmit("review_round_finalized")
        return Result.success(result)
    }

    override suspend fun publishReviewRoundResults(
        roundId: String,
        hodId: String?
    ): Result<Map<String, Any?>> {
        val result = mutableMapOf<String, Any?>("status" to "published", "round_id" to roundId)
        try {
            val response = client.postgrest.rpc(
                function = "publish_review_round_results",
                parameters = buildJsonObject {
                    put("p_round_id", roundId)
                    hodId?.let { put("p_hod_id", it) }
                }
            )
            val obj = jsonParser.decodeFromString<JsonObject>(response.data)
            obj.forEach { (k, v) ->
                result[k] = v.jsonPrimitive.content
            }
        } catch (_: Exception) { }

        updateCachedRoundStatus(roundId, ResultStatus.PUBLISHED)
        devRolePreferences.clearAllPublishedResults()
        _resultEvents.tryEmit("review_round_published")
        return Result.success(result)
    }

    override suspend fun getStudentPublishedResults(studentId: String?): Result<List<StudentPublishedResultItem>> {
        val targetStudentId = studentId ?: client.auth.currentUserOrNull()?.id ?: ""
        try {
            val response = client.postgrest.rpc(
                function = "get_student_published_results",
                parameters = buildJsonObject {
                    if (targetStudentId.isNotBlank()) put("p_student_id", targetStudentId)
                }
            )
            val list = jsonParser.decodeFromString<List<StudentPublishedResultItem>>(response.data)
            devRolePreferences.saveStudentPublishedResults(targetStudentId, jsonParser.encodeToString(list))
            return Result.success(list)
        } catch (_: Exception) { }

        val cached = devRolePreferences.getCachedStudentPublishedResults(targetStudentId)
        if (!cached.isNullOrBlank()) {
            try {
                val list = jsonParser.decodeFromString<List<StudentPublishedResultItem>>(cached)
                return Result.success(list)
            } catch (_: Exception) { }
        }

        return Result.success(emptyList())
    }

    override suspend fun getStudentPublishedResultDetail(snapshotId: String): Result<StudentPublishedResultDetail> {
        try {
            val response = client.postgrest.rpc(
                function = "get_student_published_result_detail",
                parameters = buildJsonObject {
                    put("p_snapshot_id", snapshotId)
                }
            )
            val detail = jsonParser.decodeFromString<StudentPublishedResultDetail>(response.data)
            devRolePreferences.saveStudentPublishedResultDetail(snapshotId, jsonParser.encodeToString(detail))
            return Result.success(detail)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedStudentPublishedResultDetail(snapshotId)
            if (cached != null) {
                try {
                    return Result.success(jsonParser.decodeFromString(cached))
                } catch (_: Exception) { }
            }
            return Result.failure(e)
        }
    }

    private fun updateCachedRoundStatus(roundId: String, newStatus: ResultStatus) {
        val cached = devRolePreferences.getCachedHodResultRounds() ?: return
        try {
            val list = jsonParser.decodeFromString<List<HodResultRoundItem>>(cached)
            val updated = list.map {
                if (it.id == roundId) {
                    it.copy(
                        resultStatus = newStatus.technicalName
                    )
                } else it
            }
            devRolePreferences.saveHodResultRounds(jsonParser.encodeToString(updated))
        } catch (_: Exception) { }
    }
}
