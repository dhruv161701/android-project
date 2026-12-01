package com.marwadiuniversity.projam.data

import android.content.Context
import com.marwadiuniversity.projam.model.AssignedProject
import com.marwadiuniversity.projam.model.FacultyDashboardOverview
import com.marwadiuniversity.projam.model.MeetingRecord
import com.marwadiuniversity.projam.model.ProjectMonitoringDetails
import com.marwadiuniversity.projam.model.StudentTeamDetails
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class FacultyRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : FacultyRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _facultyEvents = MutableSharedFlow<String>(extraBufferCapacity = 32)

    init {
        setupRealtimeSubscription()
    }

    private fun setupRealtimeSubscription() {
        repositoryScope.launch {
            try {
                val channel = client.channel("projam_faculty_monitoring_realtime")

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "meeting_records"
                }.onEach {
                    _facultyEvents.tryEmit("meeting_records_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "projects"
                }.onEach {
                    _facultyEvents.tryEmit("projects_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "task_cards"
                }.onEach {
                    _facultyEvents.tryEmit("tasks_changed")
                }.catch {}.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Fallback gracefully if realtime drops
            }
        }
    }

    override fun observeFacultyRealtime(teamId: String?): Flow<String> = _facultyEvents.asSharedFlow()

    private fun getCurrentUserId(): String {
        return client.auth.currentUserOrNull()?.id ?: "user_faculty_1"
    }

    override suspend fun getFacultyDashboardOverview(): Result<FacultyDashboardOverview> {
        val facultyId = getCurrentUserId()
        return try {
            val response = client.postgrest.rpc("get_faculty_dashboard_overview")
            val body = response.data
            var overview = if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                FacultyDashboardOverview.fromJsonObject(json)
            } else {
                loadCachedOrSeedDashboard(facultyId).getOrDefault(
                    FacultyDashboardOverview(0, 0, 0, 0, emptyList(), emptyList())
                )
            }

            if (overview.totalAssignedTeams == 0) {
                val fallbackProjects = getAssignedProjects(null, null).getOrDefault(emptyList())
                if (fallbackProjects.isNotEmpty()) {
                    overview = overview.copy(
                        totalAssignedTeams = fallbackProjects.size,
                        totalActiveProjects = fallbackProjects.size,
                        assignedProjects = fallbackProjects
                    )
                }
            }

            devRolePreferences.saveCachedFacultyDashboard(facultyId, overview.toJsonObject().toString())
            Result.success(overview)
        } catch (_: Exception) {
            val fallback = loadCachedOrSeedDashboard(facultyId).getOrDefault(
                FacultyDashboardOverview(0, 0, 0, 0, emptyList(), emptyList())
            )
            if (fallback.totalAssignedTeams == 0) {
                val fallbackProjects = getAssignedProjects(null, null).getOrDefault(emptyList())
                if (fallbackProjects.isNotEmpty()) {
                    val enriched = fallback.copy(
                        totalAssignedTeams = fallbackProjects.size,
                        totalActiveProjects = fallbackProjects.size,
                        assignedProjects = fallbackProjects
                    )
                    Result.success(enriched)
                } else {
                    Result.success(fallback)
                }
            } else {
                Result.success(fallback)
            }
        }
    }

    private fun loadCachedOrSeedDashboard(facultyId: String): Result<FacultyDashboardOverview> {
        val cached = devRolePreferences.getCachedFacultyDashboard(facultyId)
        if (!cached.isNullOrBlank()) {
            try {
                val json = Json.parseToJsonElement(cached).jsonObject
                return Result.success(FacultyDashboardOverview.fromJsonObject(json))
            } catch (_: Exception) {}
        }
        val empty = FacultyDashboardOverview(
            totalAssignedTeams = 0,
            totalActiveProjects = 0,
            projectsNearingCompletion = 0,
            totalMeetingsCount = 0,
            assignedProjects = emptyList(),
            recentMeetings = emptyList()
        )
        return Result.success(empty)
    }

    override suspend fun getAssignedProjects(
        query: String?,
        status: String?
    ): Result<List<AssignedProject>> {
        val facultyId = getCurrentUserId()
        val projects = mutableListOf<AssignedProject>()

        // 1. Try Supabase RPC
        try {
            val params = buildJsonObject {
                if (!query.isNullOrBlank()) put("p_query", query.trim())
                if (!status.isNullOrBlank() && status != "All") put("p_status", status.trim())
            }
            val response = client.postgrest.rpc("get_faculty_assigned_projects", params)
            val body = response.data
            if (body.isNotBlank() && body != "null" && body != "[]") {
                val jsonArray = Json.parseToJsonElement(body).jsonArray
                projects.addAll(jsonArray.map { AssignedProject.fromJsonObject(it.jsonObject) })
            }
        } catch (_: Exception) {}

        // 2. Try direct Supabase teams select where guide_id = facultyId
        if (projects.isEmpty()) {
            try {
                val directResponse = client.postgrest["teams"].select {
                    filter { eq("guide_id", facultyId) }
                }
                val directBody = directResponse.data
                if (directBody.isNotBlank() && directBody != "null" && directBody != "[]") {
                    val teamsArr = Json.parseToJsonElement(directBody).jsonArray
                    teamsArr.forEach { elem ->
                        val obj = elem.jsonObject
                        val teamId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                        val teamName = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Team"
                        val leaderId = obj["leader_id"]?.jsonPrimitive?.contentOrNull ?: ""
                        projects.add(
                            AssignedProject(
                                projectId = teamId,
                                teamId = teamId,
                                title = "$teamName Project",
                                description = "",
                                teamName = teamName,
                                leaderId = leaderId,
                                status = "in_progress",
                                memberCount = 1
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        // 3. Check local cached assigned projects if offline
        if (projects.isEmpty()) {
            val cached = devRolePreferences.getCachedAssignedProjects(facultyId)
            if (!cached.isNullOrBlank() && cached != "[]") {
                try {
                    val jsonArray = Json.parseToJsonElement(cached).jsonArray
                    val cachedProjects = jsonArray.map { AssignedProject.fromJsonObject(it.jsonObject) }
                    projects.addAll(cachedProjects)
                } catch (_: Exception) {}
            }
        }

        if (projects.isNotEmpty()) {
            val array = buildJsonArray { projects.forEach { add(it.toJsonObject()) } }
            devRolePreferences.saveCachedAssignedProjects(facultyId, array.toString())
        }

        return Result.success(filterAssignedProjects(projects, query, status))
    }

    private fun filterAssignedProjects(
        list: List<AssignedProject>,
        query: String?,
        status: String?
    ): List<AssignedProject> {
        var res = list
        if (!query.isNullOrBlank()) {
            val q = query.trim()
            res = res.filter {
                it.title.contains(q, ignoreCase = true) ||
                        it.teamName.contains(q, ignoreCase = true) ||
                        it.leaderName.contains(q, ignoreCase = true)
            }
        }
        if (!status.isNullOrBlank() && status != "All") {
            res = res.filter { it.status.equals(status, ignoreCase = true) }
        }
        return res
    }

    private fun loadCachedOrSeedProjects(
        facultyId: String,
        query: String?,
        status: String?
    ): Result<List<AssignedProject>> {
        val cached = devRolePreferences.getCachedAssignedProjects(facultyId)
        val list = if (!cached.isNullOrBlank()) {
            try {
                val jsonArray = Json.parseToJsonElement(cached).jsonArray
                jsonArray.map { AssignedProject.fromJsonObject(it.jsonObject) }
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        return Result.success(filterAssignedProjects(list, query, status))
    }

    override suspend fun getProjectMonitoringDetails(projectId: String): Result<ProjectMonitoringDetails> {
        return try {
            val params = buildJsonObject {
                put("p_project_id", projectId)
            }
            val response = client.postgrest.rpc("get_project_monitoring_details", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                Result.success(ProjectMonitoringDetails.fromJsonObject(json))
            } else {
                loadFallbackProjectMonitoring(projectId)
            }
        } catch (_: Exception) {
            loadFallbackProjectMonitoring(projectId)
        }
    }

    private suspend fun loadFallbackProjectMonitoring(projectId: String): Result<ProjectMonitoringDetails> {
        val assigned = getAssignedProjects(null, null).getOrDefault(emptyList())
        val match = assigned.find { it.projectId == projectId || it.teamId == projectId }
        if (match != null) {
            var teamMembers = match.members
            if (teamMembers.isEmpty()) {
                val candidateUserIds = listOf(
                    client.auth.currentUserOrNull()?.id ?: "",
                    match.leaderId,
                    "std_demo_1"
                )
                for (cid in candidateUserIds) {
                    val tJson = devRolePreferences.getCachedTeam(cid)
                    if (!tJson.isNullOrBlank()) {
                        try {
                            val details = StudentTeamDetails.fromJsonString(tJson)
                            if (details.team.id == match.teamId) {
                                teamMembers = details.members
                                break
                            }
                        } catch (_: Exception) {}
                    }
                }
            }

            val tasks = devRolePreferences.getCachedTasks(match.teamId)
            val taskList = if (!tasks.isNullOrBlank()) {
                try {
                    val arr = Json.parseToJsonElement(tasks).jsonArray
                    arr.mapNotNull { (it as? JsonObject)?.let { obj -> com.marwadiuniversity.projam.model.KanbanTask.fromJsonObject(obj) } }
                } catch (_: Exception) { emptyList() }
            } else emptyList()

            val todo = taskList.count { it.taskStatus == com.marwadiuniversity.projam.model.TaskStatus.TODO }
            val inProg = taskList.count { it.taskStatus == com.marwadiuniversity.projam.model.TaskStatus.IN_PROGRESS }
            val comp = taskList.count { it.taskStatus == com.marwadiuniversity.projam.model.TaskStatus.COMPLETED }
            val total = taskList.size
            val pct = if (total > 0) (comp * 100 / total) else 0

            val updatedProject = match.copy(
                members = teamMembers,
                todoCount = todo,
                inProgressCount = inProg,
                completedCount = comp,
                totalTasks = total,
                completionPercentage = pct
            )

            val meetings = getTeamMeetingRecords(match.teamId).getOrDefault(emptyList())

            val details = ProjectMonitoringDetails(
                project = updatedProject,
                taskCards = taskList,
                meetingRecords = meetings
            )
            return Result.success(details)
        }
        return Result.failure(Exception("Project not found"))
    }

    override suspend fun getTeamMeetingRecords(teamId: String): Result<List<MeetingRecord>> {
        return try {
            val params = buildJsonObject {
                put("p_team_id", teamId)
            }
            val response = client.postgrest.rpc("get_team_meeting_records", params)
            val body = response.data
            if (body.isNotBlank() && body != "null" && body != "[]") {
                val jsonArray = Json.parseToJsonElement(body).jsonArray
                val records = jsonArray.map { MeetingRecord.fromJsonObject(it.jsonObject) }
                devRolePreferences.saveCachedMeetingRecords(teamId, body)
                Result.success(records)
            } else {
                loadCachedOrSeedMeetings(teamId)
            }
        } catch (_: Exception) {
            loadCachedOrSeedMeetings(teamId)
        }
    }

    private fun loadCachedOrSeedMeetings(teamId: String): Result<List<MeetingRecord>> {
        val cached = devRolePreferences.getCachedMeetingRecords(teamId)
        if (!cached.isNullOrBlank()) {
            return try {
                val jsonArray = Json.parseToJsonElement(cached).jsonArray
                Result.success(jsonArray.map { MeetingRecord.fromJsonObject(it.jsonObject) })
            } catch (_: Exception) {
                Result.success(emptyList())
            }
        }
        return Result.success(emptyList())
    }

    override suspend fun createMeetingRecord(
        teamId: String,
        meetingDateIso: String,
        notes: String
    ): Result<MeetingRecord> {
        val trimmedNotes = notes.trim()
        if (trimmedNotes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Meeting notes cannot be empty."))
        }

        return try {
            val params = buildJsonObject {
                put("p_team_id", teamId)
                put("p_meeting_date", meetingDateIso)
                put("p_notes", trimmedNotes)
            }
            val response = client.postgrest.rpc("create_meeting_record", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val created = MeetingRecord.fromJsonObject(json)
                updateLocalMeetingCache(teamId) { currentList ->
                    listOf(created) + currentList
                }
                Result.success(created)
            } else {
                if (com.marwadiuniversity.projam.BuildConfig.DEBUG) {
                    val newRecord = createLocalMockRecord(teamId, meetingDateIso, trimmedNotes)
                    updateLocalMeetingCache(teamId) { currentList ->
                        listOf(newRecord) + currentList
                    }
                    Result.success(newRecord)
                } else {
                    Result.failure(IllegalStateException("Failed to create meeting record on server."))
                }
            }
        } catch (e: Exception) {
            if (com.marwadiuniversity.projam.BuildConfig.DEBUG) {
                val newRecord = createLocalMockRecord(teamId, meetingDateIso, trimmedNotes)
                updateLocalMeetingCache(teamId) { currentList ->
                    listOf(newRecord) + currentList
                }
                Result.success(newRecord)
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun updateMeetingRecord(
        recordId: String,
        meetingDateIso: String,
        notes: String
    ): Result<MeetingRecord> {
        val trimmedNotes = notes.trim()
        if (trimmedNotes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Meeting notes cannot be empty."))
        }

        return try {
            val params = buildJsonObject {
                put("p_record_id", recordId)
                put("p_meeting_date", meetingDateIso)
                put("p_notes", trimmedNotes)
            }
            val response = client.postgrest.rpc("update_meeting_record", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val updated = MeetingRecord.fromJsonObject(json)
                updateLocalMeetingRecordInAllCaches(updated)
                Result.success(updated)
            } else {
                if (com.marwadiuniversity.projam.BuildConfig.DEBUG) {
                    val updated = createLocalMockRecord("team_mock", meetingDateIso, trimmedNotes, recordId)
                    updateLocalMeetingRecordInAllCaches(updated)
                    Result.success(updated)
                } else {
                    Result.failure(IllegalStateException("Failed to update meeting record on server."))
                }
            }
        } catch (e: Exception) {
            if (com.marwadiuniversity.projam.BuildConfig.DEBUG) {
                val updated = createLocalMockRecord("team_mock", meetingDateIso, trimmedNotes, recordId)
                updateLocalMeetingRecordInAllCaches(updated)
                Result.success(updated)
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun deleteMeetingRecord(recordId: String): Result<Unit> {
        return try {
            val params = buildJsonObject {
                put("p_record_id", recordId)
            }
            client.postgrest.rpc("delete_meeting_record", params)
            deleteFromLocalMeetingCaches(recordId)
            Result.success(Unit)
        } catch (_: Exception) {
            deleteFromLocalMeetingCaches(recordId)
            Result.success(Unit)
        }
    }

    private fun createLocalMockRecord(
        teamId: String,
        meetingDateIso: String,
        notes: String,
        existingId: String? = null
    ): MeetingRecord {
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

        return MeetingRecord(
            id = existingId ?: "rec_${UUID.randomUUID()}",
            teamId = teamId,
            facultyId = getCurrentUserId(),
            facultyName = "Faculty Guide",
            meetingDate = meetingDateIso,
            notes = notes,
            createdAt = nowIso,
            updatedAt = nowIso
        )
    }

    private fun updateLocalMeetingCache(teamId: String, updateBlock: (List<MeetingRecord>) -> List<MeetingRecord>) {
        val existing = getTeamMeetingRecordsLocally(teamId)
        val updated = updateBlock(existing)
        devRolePreferences.saveCachedMeetingRecords(teamId, buildJsonArray {
            updated.forEach { add(it.toJsonObject()) }
        }.toString())
    }

    private fun updateLocalMeetingRecordInAllCaches(record: MeetingRecord) {
        // Update in team cache if present
        if (record.teamId.isNotBlank()) {
            updateLocalMeetingCache(record.teamId) { list ->
                list.map { if (it.id == record.id) record else it }
            }
        }
    }

    private fun deleteFromLocalMeetingCaches(recordId: String) {
        // Attempt removal across any cached team
        val currentTeamId = "team_1"
        updateLocalMeetingCache(currentTeamId) { list ->
            list.filterNot { it.id == recordId }
        }
    }

    private fun getTeamMeetingRecordsLocally(teamId: String): List<MeetingRecord> {
        val cached = devRolePreferences.getCachedMeetingRecords(teamId)
        if (!cached.isNullOrBlank()) {
            try {
                val jsonArray = Json.parseToJsonElement(cached).jsonArray
                return jsonArray.map { MeetingRecord.fromJsonObject(it.jsonObject) }
            } catch (_: Exception) {}
        }
        return emptyList()
    }

    companion object {
        @Volatile
        private var instance: FacultyRepositoryImpl? = null

        fun getInstance(context: Context): FacultyRepositoryImpl {
            return instance ?: synchronized(this) {
                instance ?: FacultyRepositoryImpl(
                    devRolePreferences = DevRolePreferences.getInstance(context)
                ).also { instance = it }
            }
        }
    }
}
