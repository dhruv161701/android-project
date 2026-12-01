package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.TeamGuideStatus
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.util.Locale

class GuideRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : GuideRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _guideEvents = MutableSharedFlow<String>(extraBufferCapacity = 32)

    init {
        setupRealtimeSubscription()
    }

    private fun setupRealtimeSubscription() {
        repositoryScope.launch {
            try {
                val channel = client.channel("projam_guide_realtime")
                val requestFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "guide_requests"
                }

                requestFlow.onEach {
                    _guideEvents.tryEmit("guide_request_changed")
                }.catch {
                    // Ignore connection drop
                }.launchIn(this)

                val projectFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "projects"
                }

                projectFlow.onEach {
                    _guideEvents.tryEmit("project_guide_changed")
                }.catch {
                    // Ignore connection drop
                }.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Supabase realtime channel failure fallback
            }
        }
    }

    override fun observeGuideRealtime(): Flow<String> = _guideEvents.asSharedFlow()

    override suspend fun getEligibleFaculty(
        department: String?,
        query: String?
    ): Result<List<FacultyMember>> {
        return try {
            val params = buildJsonObject {
                if (!department.isNullOrBlank() && department != "All" && department != "All Departments") {
                    put("p_department", department.trim())
                }
                if (!query.isNullOrBlank()) {
                    put("p_query", query.trim())
                }
            }

            val response = client.postgrest.rpc("get_eligible_faculty", params)
            val body = response.data
            if (body.isNotBlank() && body != "null" && body != "[]") {
                val jsonArray = Json.parseToJsonElement(body).jsonArray
                val facultyList = jsonArray.map { FacultyMember.fromJsonObject(it.jsonObject) }
                devRolePreferences.saveCachedFaculty(body)
                Result.success(facultyList)
            } else {
                val cached = devRolePreferences.getCachedFaculty()
                if (!cached.isNullOrBlank()) {
                    val jsonArray = Json.parseToJsonElement(cached).jsonArray
                    val facultyList = jsonArray.map { FacultyMember.fromJsonObject(it.jsonObject) }
                    Result.success(filterFaculty(facultyList, department, query))
                } else {
                    Result.success(emptyList())
                }
            }
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedFaculty()
            if (!cached.isNullOrBlank()) {
                try {
                    val jsonArray = Json.parseToJsonElement(cached).jsonArray
                    val facultyList = jsonArray.map { FacultyMember.fromJsonObject(it.jsonObject) }
                    Result.success(filterFaculty(facultyList, department, query))
                } catch (_: Exception) {
                    Result.failure(e)
                }
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun getTeamGuideStatus(teamId: String): Result<TeamGuideStatus> {
        return try {
            val params = buildJsonObject {
                put("p_team_id", teamId)
            }
            val response = client.postgrest.rpc("get_team_guide_status", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val status = TeamGuideStatus.fromJsonObject(json)
                devRolePreferences.saveCachedTeamGuideStatus(teamId, status.toJsonObject().toString())
                Result.success(status)
            } else {
                val cached = devRolePreferences.getCachedTeamGuideStatus(teamId)
                if (!cached.isNullOrBlank()) {
                    val json = Json.parseToJsonElement(cached).jsonObject
                    Result.success(TeamGuideStatus.fromJsonObject(json))
                } else {
                    Result.success(TeamGuideStatus(teamId = teamId, isLeader = true))
                }
            }
        } catch (_: Exception) {
            val cached = devRolePreferences.getCachedTeamGuideStatus(teamId)
            if (!cached.isNullOrBlank()) {
                try {
                    val json = Json.parseToJsonElement(cached).jsonObject
                    Result.success(TeamGuideStatus.fromJsonObject(json))
                } catch (_: Exception) {
                    Result.success(TeamGuideStatus(teamId = teamId, isLeader = true))
                }
            } else {
                Result.success(TeamGuideStatus(teamId = teamId, isLeader = true))
            }
        }
    }

    override suspend fun sendGuideRequest(
        teamId: String,
        facultyId: String,
        message: String?
    ): Result<GuideRequest> {
        return try {
            val params = buildJsonObject {
                put("p_team_id", teamId)
                put("p_faculty_id", facultyId)
                if (!message.isNullOrBlank()) {
                    put("p_message", message.trim())
                }
            }
            val response = client.postgrest.rpc("send_guide_request", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val request = GuideRequest.fromJsonObject(json)
                _guideEvents.tryEmit("guide_request_created")
                Result.success(request)
            } else {
                Result.failure(IllegalStateException("Empty response from server when sending guide request"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun cancelGuideRequest(requestId: String): Result<Unit> {
        return try {
            val params = buildJsonObject {
                put("p_request_id", requestId)
            }
            client.postgrest.rpc("cancel_guide_request", params)
            _guideEvents.tryEmit("guide_request_cancelled")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFacultyGuideRequests(statusFilter: String?): Result<List<GuideRequest>> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            val params = buildJsonObject {
                if (!statusFilter.isNullOrBlank() && statusFilter != "all") {
                    put("p_status", statusFilter.trim())
                }
            }
            val response = client.postgrest.rpc("get_faculty_guide_requests", params)
            val body = response.data
            val requests = if (body.isNotBlank() && body != "null") {
                val jsonArray = Json.parseToJsonElement(body).jsonArray
                jsonArray.map { GuideRequest.fromJsonObject(it.jsonObject) }
            } else {
                emptyList()
            }

            devRolePreferences.saveCachedGuideRequests(
                user.id,
                buildJsonArray { requests.forEach { add(it.toJsonObject()) } }.toString()
            )
            Result.success(filterRequests(requests, statusFilter))
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedGuideRequests(user.id)
            if (!cached.isNullOrBlank()) {
                try {
                    val jsonArray = Json.parseToJsonElement(cached).jsonArray
                    val requests = jsonArray.map { GuideRequest.fromJsonObject(it.jsonObject) }
                    Result.success(filterRequests(requests, statusFilter))
                } catch (_: Exception) {
                    Result.failure(e)
                }
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun respondToGuideRequest(
        requestId: String,
        action: String,
        remarks: String?
    ): Result<GuideRequest> {
        val normalizedAction = action.lowercase(Locale.ROOT).trim()

        return try {
            val params = buildJsonObject {
                put("p_request_id", requestId)
                put("p_action", normalizedAction)
                if (!remarks.isNullOrBlank()) {
                    put("p_remarks", remarks.trim())
                }
            }
            val response = client.postgrest.rpc("respond_guide_request", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val req = GuideRequest.fromJsonObject(json)

                val facultyUser = client.auth.currentUserOrNull()
                if (facultyUser != null) {
                    devRolePreferences.clearCachedFacultyDashboard(facultyUser.id)
                }

                _guideEvents.tryEmit("guide_request_updated")
                Result.success(req)
            } else {
                Result.failure(IllegalStateException("Empty response when responding to guide request"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun filterFaculty(list: List<FacultyMember>, department: String?, query: String?): List<FacultyMember> {
        return list.filter { faculty ->
            val matchesDept = department.isNullOrBlank() || department == "All" || department == "All Departments" ||
                    faculty.department.equals(department, ignoreCase = true)
            val matchesQuery = query.isNullOrBlank() ||
                    faculty.fullName.contains(query, ignoreCase = true) ||
                    faculty.email.contains(query, ignoreCase = true) ||
                    faculty.designation.contains(query, ignoreCase = true)
            matchesDept && matchesQuery
        }
    }

    private fun filterRequests(list: List<GuideRequest>, statusFilter: String?): List<GuideRequest> {
        if (statusFilter.isNullOrBlank() || statusFilter == "all") return list
        return list.filter { it.status.technicalName.equals(statusFilter, ignoreCase = true) }
    }
}
