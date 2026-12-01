package com.marwadiuniversity.projam.data

import android.content.Context
import com.marwadiuniversity.projam.model.EligibleStudent
import com.marwadiuniversity.projam.model.Project
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.Team
import com.marwadiuniversity.projam.model.TeamInvitation
import com.marwadiuniversity.projam.model.TeamMember
import com.marwadiuniversity.projam.model.UserRole
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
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

class StudentRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : StudentRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _realtimeEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)

    init {
        setupSupabaseRealtime()
    }

    private fun setupSupabaseRealtime() {
        repositoryScope.launch {
            try {
                val user = client.auth.currentUserOrNull() ?: return@launch
                val channel = client.channel("projam_realtime_channel")

                val invitationsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "team_invitations"
                }
                val membersFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "team_members"
                }

                invitationsFlow.onEach {
                    _realtimeEvents.tryEmit("invitation_changed")
                }.catch {
                    // Ignore or log connection drop
                }.launchIn(this)

                membersFlow.onEach {
                    _realtimeEvents.tryEmit("team_member_changed")
                }.catch {
                    // Ignore or log connection drop
                }.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Realtime unavailable
            }
        }
    }

    override fun observeRealtimeEvents(): Flow<String> = _realtimeEvents.asSharedFlow()

    override suspend fun getMyTeamDetails(): Result<StudentTeamDetails?> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        // 1. Try querying Supabase via RPC
        return try {
            val response = client.postgrest.rpc("get_my_team_details")
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val details = StudentTeamDetails.fromJsonString(body)
                devRolePreferences.saveCachedTeam(user.id, details.toJsonString())
                Result.success(details)
            } else {
                // Authoritative response from server: user has NO active team
                devRolePreferences.clearCachedTeam(user.id)
                Result.success(null)
            }
        } catch (e: Exception) {
            // Check offline/cached team data ONLY on network/exception
            val cached = devRolePreferences.getCachedTeam(user.id)
            if (!cached.isNullOrBlank()) {
                try {
                    val details = StudentTeamDetails.fromJsonString(cached)
                    Result.success(details)
                } catch (_: Exception) {
                    Result.failure(e)
                }
            } else {
                Result.success(null)
            }
        }
    }

    override suspend fun createTeamAndProject(
        teamName: String,
        projectTitle: String,
        projectDescription: String
    ): Result<StudentTeamDetails> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        val trimmedTeamName = teamName.trim()
        val trimmedTitle = projectTitle.trim()
        val trimmedDesc = projectDescription.trim()

        if (trimmedTeamName.isBlank()) {
            return Result.failure(IllegalArgumentException("Team name cannot be empty."))
        }
        if (trimmedTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Project title cannot be empty."))
        }
        if (trimmedDesc.isBlank()) {
            return Result.failure(IllegalArgumentException("Project description cannot be empty."))
        }

        // Attempt atomic creation in Supabase via RPC
        return try {
            val response = client.postgrest.rpc(
                function = "create_team_and_project",
                parameters = buildJsonObject {
                    put("p_team_name", trimmedTeamName)
                    put("p_project_title", trimmedTitle)
                    put("p_project_description", trimmedDesc)
                }
            )
            val body = response.data
            val details = StudentTeamDetails.fromJsonString(body)
            devRolePreferences.saveCachedTeam(user.id, details.toJsonString())
            _realtimeEvents.tryEmit("team_created")
            Result.success(details)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "create_team_and_project failed: ${e.message}", e)
            if (e.message?.contains("already belongs to an active team", ignoreCase = true) == true) {
                Result.failure(IllegalStateException("A student can belong to only one active team at a time."))
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun searchEligibleStudents(
        query: String,
        teamId: String
    ): Result<List<EligibleStudent>> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return Result.success(emptyList())
        }

        val students = mutableListOf<EligibleStudent>()

        try {
            val response = client.postgrest.rpc(
                function = "search_eligible_students",
                parameters = buildJsonObject {
                    put("p_query", trimmedQuery)
                    put("p_team_id", teamId)
                }
            )
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val element = Json.parseToJsonElement(body)
                val rpcStudents = element.jsonArray.mapNotNull {
                    (it as? JsonObject)?.let { obj -> EligibleStudent.fromJsonObject(obj) }
                }
                students.addAll(rpcStudents)
            }
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "search_eligible_students failed: ${e.message}", e)
        }

        // Strictly exclude any faculty or HOD accounts from student search results
        val nonStudentIds = mutableSetOf<String>()
        val nonStudentEmails = mutableSetOf<String>()
        devRolePreferences.getCachedUserDirectory()?.let { dirJson ->
            try {
                val arr = Json.parseToJsonElement(dirJson).jsonArray
                arr.forEach { elem ->
                    val obj = elem.jsonObject
                    val roleStr = obj["role"]?.jsonPrimitive?.contentOrNull?.lowercase()
                    if (roleStr != null && roleStr != "student") {
                        obj["id"]?.jsonPrimitive?.contentOrNull?.let { nonStudentIds.add(it) }
                        obj["email"]?.jsonPrimitive?.contentOrNull?.let { nonStudentEmails.add(it.lowercase()) }
                    }
                }
            } catch (_: Exception) {}
        }

        val strictlyStudents = students.filterNot { student ->
            val devRole = devRolePreferences.getRole(student.id)
            devRole == UserRole.FACULTY || devRole == UserRole.HOD ||
                    nonStudentIds.contains(student.id) ||
                    nonStudentEmails.contains(student.email.lowercase())
        }

        return Result.success(strictlyStudents)
    }

    override suspend fun sendTeamInvitation(
        teamId: String,
        recipientId: String,
        recipientEmail: String?,
        recipientName: String?
    ): Result<TeamInvitation> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        if (recipientId == user.id) {
            return Result.failure(IllegalArgumentException("Team leader cannot invite themselves."))
        }

        return try {
            val response = client.postgrest.rpc(
                function = "send_team_invitation",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                    put("p_recipient_id", recipientId)
                }
            )
            val body = response.data
            val remoteInv = TeamInvitation.fromJsonObject(Json.parseToJsonElement(body).jsonObject)
            val invitation = if (remoteInv.recipientEmail.isNullOrBlank() && !recipientEmail.isNullOrBlank()) {
                remoteInv.copy(recipientEmail = recipientEmail, recipientName = recipientName ?: remoteInv.recipientName)
            } else {
                remoteInv
            }
            _realtimeEvents.tryEmit("invitation_sent")
            Result.success(invitation)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "send_team_invitation failed: ${e.message}", e)
            if (e.message?.contains("already belongs to an active team", ignoreCase = true) == true) {
                Result.failure(IllegalStateException("Student already belongs to an active team."))
            } else if (e.message?.contains("already pending", ignoreCase = true) == true) {
                Result.failure(IllegalStateException("A pending invitation already exists for this student."))
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun getMyReceivedInvitations(): Result<List<TeamInvitation>> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            val response = client.postgrest.rpc("get_my_received_invitations")
            val body = response.data
            val list = if (body.isNotBlank() && body != "null") {
                val element = Json.parseToJsonElement(body)
                element.jsonArray.mapNotNull {
                    (it as? JsonObject)?.let { obj -> TeamInvitation.fromJsonObject(obj) }
                }
            } else {
                emptyList()
            }
            val array = buildJsonArray {
                list.forEach { add(it.toJsonObject()) }
            }
            devRolePreferences.saveCachedInvitations(user.id, array.toString())
            Result.success(list)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "get_my_received_invitations failed: ${e.message}", e)
            val cached = devRolePreferences.getCachedInvitations(user.id)
            if (!cached.isNullOrBlank()) {
                try {
                    val element = Json.parseToJsonElement(cached)
                    val list = element.jsonArray.mapNotNull {
                        (it as? JsonObject)?.let { obj -> TeamInvitation.fromJsonObject(obj) }
                    }
                    return Result.success(list)
                } catch (_: Exception) {}
            }
            Result.failure(e)
        }
    }

    override suspend fun getTeamSentInvitations(teamId: String): Result<List<TeamInvitation>> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            val response = client.postgrest.rpc(
                function = "get_team_invitations",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            val body = response.data
            val list = if (body.isNotBlank() && body != "null") {
                val element = Json.parseToJsonElement(body)
                element.jsonArray.mapNotNull {
                    (it as? JsonObject)?.let { obj -> TeamInvitation.fromJsonObject(obj) }
                }
            } else {
                emptyList()
            }
            Result.success(list)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "get_team_invitations failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    override suspend fun acceptTeamInvitation(invitationId: String): Result<StudentTeamDetails> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            val response = client.postgrest.rpc(
                function = "accept_team_invitation",
                parameters = buildJsonObject {
                    put("p_invitation_id", invitationId)
                }
            )
            val body = response.data
            val details = StudentTeamDetails.fromJsonString(body)
            devRolePreferences.saveCachedTeam(user.id, details.toJsonString())
            _realtimeEvents.tryEmit("invitation_accepted")
            Result.success(details)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "accept_team_invitation failed: ${e.message}", e)
            if (e.message?.contains("already belongs to an active team", ignoreCase = true) == true) {
                Result.failure(IllegalStateException("You already belong to an active team."))
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun rejectTeamInvitation(invitationId: String): Result<Unit> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            client.postgrest.rpc(
                function = "reject_team_invitation",
                parameters = buildJsonObject {
                    put("p_invitation_id", invitationId)
                }
            )
            _realtimeEvents.tryEmit("invitation_rejected")
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "reject_team_invitation failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    override suspend fun removeTeamMember(
        teamId: String,
        memberUserId: String
    ): Result<StudentTeamDetails> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        if (memberUserId == user.id) {
            return Result.failure(IllegalStateException("Team leader cannot remove themselves from the team."))
        }

        return try {
            val response = client.postgrest.rpc(
                function = "remove_team_member",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                    put("p_member_user_id", memberUserId)
                }
            )
            val body = response.data
            val details = StudentTeamDetails.fromJsonString(body)
            devRolePreferences.saveCachedTeam(user.id, details.toJsonString())
            devRolePreferences.clearCachedTeam(memberUserId)
            _realtimeEvents.tryEmit("member_removed")
            Result.success(details)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "remove_team_member failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    override suspend fun leaveTeam(teamId: String): Result<Unit> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            client.postgrest.rpc(
                function = "leave_team",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            devRolePreferences.clearCachedTeam(user.id)
            _realtimeEvents.tryEmit("member_left")
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("StudentRepository", "leave_team failed: ${e.message}", e)
            if (e.message?.contains("leader cannot leave", ignoreCase = true) == true) {
                Result.failure(IllegalStateException("Team leader cannot leave the team without transferring leadership."))
            } else {
                Result.failure(e)
            }
        }
    }

    companion object {
        @Volatile
        private var instance: StudentRepositoryImpl? = null

        fun getInstance(context: Context): StudentRepositoryImpl {
            return instance ?: synchronized(this) {
                instance ?: StudentRepositoryImpl(
                    devRolePreferences = DevRolePreferences.getInstance(context)
                ).also { instance = it }
            }
        }
    }
}
