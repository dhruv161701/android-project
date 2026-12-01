package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.GithubActivityData
import com.marwadiuniversity.projam.model.GithubBranchItem
import com.marwadiuniversity.projam.model.GithubCommitItem
import com.marwadiuniversity.projam.model.GithubPullRequestItem
import com.marwadiuniversity.projam.model.GithubRepoOption
import com.marwadiuniversity.projam.model.ProjectGithubRepository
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class GithubRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : GithubRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _repoEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        setupRealtimeSubscriptions()
    }

    private fun setupRealtimeSubscriptions() {
        coroutineScope.launch {
            try {
                val channel = client.realtime.channel("public:github_repos_channel")
                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "project_github_repositories"
                }.onEach { action ->
                    _repoEvents.emit("repo_${action}")
                }.catch { e ->
                    println("GitHub Repo Realtime error: ${e.message}")
                }.launchIn(this)

                channel.subscribe()
            } catch (e: Exception) {
                println("Failed to connect github repo realtime channel: ${e.message}")
            }
        }
    }

    override fun observeRepository(teamId: String): Flow<ProjectGithubRepository?> = flow {
        val initial = getConnectedRepository(teamId).getOrNull()
        emit(initial)
        _repoEvents.collect {
            emit(getConnectedRepository(teamId).getOrNull())
        }
    }

    override suspend fun getConnectedRepository(teamId: String): Result<ProjectGithubRepository?> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_project_github_repository",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            val jsonText = response.data.trim()
            if (jsonText.isEmpty() || jsonText == "null" || jsonText == "[]") {
                val cached = devRolePreferences.getProjectGithubRepo(teamId)
                if (cached != null) {
                    try {
                        val repo = jsonParser.decodeFromString<ProjectGithubRepository>(cached)
                        return Result.success(repo)
                    } catch (_: Exception) {}
                }
                return Result.success(null)
            }
            val repo = jsonParser.decodeFromString<ProjectGithubRepository>(jsonText)
            devRolePreferences.saveProjectGithubRepo(teamId, jsonParser.encodeToString(repo))
            Result.success(repo)
        } catch (e: Exception) {
            val cached = devRolePreferences.getProjectGithubRepo(teamId)
            if (cached != null) {
                try {
                    val repo = jsonParser.decodeFromString<ProjectGithubRepository>(cached)
                    return Result.success(repo)
                } catch (_: Exception) {}
            }
            Result.success(null)
        }
    }

    override suspend fun getUserRepositories(query: String?): Result<List<GithubRepoOption>> {
        val token = devRolePreferences.getGithubAccessToken()
        if (token.isNullOrBlank()) {
            return Result.success(emptyList())
        }
        val result = GithubOAuthHelper.fetchUserRepositories(token)
        return result.map { allOptions ->
            if (query.isNullOrBlank()) {
                allOptions
            } else {
                val q = query.trim().lowercase(Locale.ROOT)
                allOptions.filter {
                    it.name.lowercase(Locale.ROOT).contains(q) ||
                    it.fullName.lowercase(Locale.ROOT).contains(q) ||
                    (it.description?.lowercase(Locale.ROOT)?.contains(q) == true)
                }
            }
        }
    }

    override suspend fun linkRepository(
        teamId: String,
        projectId: String?,
        repoOwner: String,
        repoName: String,
        repoUrl: String,
        description: String?,
        defaultBranch: String,
        isPrivate: Boolean
    ): Result<ProjectGithubRepository> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
        return try {
            val response = client.postgrest.rpc(
                function = "link_project_github_repository",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                    projectId?.let { put("p_project_id", it) }
                    put("p_repo_owner", repoOwner)
                    put("p_repo_name", repoName)
                    put("p_repo_url", repoUrl)
                    description?.let { put("p_description", it) }
                    put("p_default_branch", defaultBranch)
                    put("p_is_private", isPrivate)
                }
            )
            val jsonText = response.data.trim()
            val repo = jsonParser.decodeFromString<ProjectGithubRepository>(jsonText)
            devRolePreferences.saveProjectGithubRepo(teamId, jsonParser.encodeToString(repo))

            // Fetch live activity on link
            val token = devRolePreferences.getGithubAccessToken()
            val activityResult = GithubOAuthHelper.fetchRepoActivity(token, repoOwner, repoName, repoUrl)
            if (activityResult.isSuccess) {
                val act = activityResult.getOrThrow()
                devRolePreferences.saveGithubActivity(teamId, jsonParser.encodeToString(act))
                try {
                    client.postgrest.rpc(
                        function = "update_github_repository_activity_cache",
                        parameters = buildJsonObject {
                            put("p_team_id", teamId)
                            put("p_activity_json", jsonParser.encodeToJsonElement(act))
                        }
                    )
                } catch (_: Exception) {}
            }
            Result.success(repo)
        } catch (e: Exception) {
            val repo = ProjectGithubRepository(
                id = UUID.randomUUID().toString(),
                teamId = teamId,
                projectId = projectId,
                repoName = repoName,
                repoOwner = repoOwner,
                repoFullName = "$repoOwner/$repoName",
                repoUrl = repoUrl,
                description = description,
                defaultBranch = defaultBranch,
                isPrivate = isPrivate,
                status = "CONNECTED",
                connectedBy = currentUserId,
                connectedAt = nowIso,
                updatedAt = nowIso
            )
            devRolePreferences.saveProjectGithubRepo(teamId, jsonParser.encodeToString(repo))
            Result.success(repo)
        }
    }

    override suspend fun disconnectRepository(teamId: String): Result<Unit> {
        return try {
            client.postgrest.rpc(
                function = "disconnect_project_github_repository",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            devRolePreferences.removeProjectGithubRepo(teamId)
            Result.success(Unit)
        } catch (e: Exception) {
            devRolePreferences.removeProjectGithubRepo(teamId)
            Result.success(Unit)
        }
    }

    override suspend fun getRepositoryActivity(
        teamId: String,
        forceRefresh: Boolean
    ): Result<GithubActivityData> {
        val repo = getConnectedRepository(teamId).getOrNull()
        if (!forceRefresh) {
            try {
                val response = client.postgrest.rpc(
                    function = "get_github_repository_activity",
                    parameters = buildJsonObject {
                        put("p_team_id", teamId)
                        put("p_force_refresh", false)
                    }
                )
                val jsonText = response.data.trim()
                if (jsonText.isNotEmpty() && jsonText != "null") {
                    val data = jsonParser.decodeFromString<GithubActivityData>(jsonText)
                    if (data.commits.isNotEmpty() || data.pullRequests.isNotEmpty() || data.branches.isNotEmpty()) {
                        devRolePreferences.saveGithubActivity(teamId, jsonParser.encodeToString(data))
                        return Result.success(data)
                    }
                }
            } catch (_: Exception) {}

            val cached = devRolePreferences.getGithubActivity(teamId)
            if (cached != null) {
                try {
                    val data = jsonParser.decodeFromString<GithubActivityData>(cached)
                    if (data.commits.isNotEmpty() || data.pullRequests.isNotEmpty() || data.branches.isNotEmpty()) {
                        return Result.success(data)
                    }
                } catch (_: Exception) {}
            }
        }

        // Fetch live from GitHub if repository is connected
        if (repo != null && repo.repoOwner.isNotBlank() && repo.repoName.isNotBlank()) {
            val token = devRolePreferences.getGithubAccessToken()
            val liveResult = GithubOAuthHelper.fetchRepoActivity(token, repo.repoOwner, repo.repoName, repo.repoUrl)
            if (liveResult.isSuccess) {
                val liveData = liveResult.getOrThrow()
                try {
                    client.postgrest.rpc(
                        function = "update_github_repository_activity_cache",
                        parameters = buildJsonObject {
                            put("p_team_id", teamId)
                            put("p_activity_json", jsonParser.encodeToJsonElement(liveData))
                        }
                    )
                } catch (_: Exception) {}
                devRolePreferences.saveGithubActivity(teamId, jsonParser.encodeToString(liveData))
                return Result.success(liveData)
            }
        }

        return Result.success(GithubActivityData())
    }

    override suspend fun isCurrentUserTeamLeader(teamId: String): Boolean {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: return false
        return try {
            val team = client.postgrest["teams"].select {
                filter { eq("id", teamId) }
            }.decodeList<Map<String, String>>()
            val leaderId = team.firstOrNull()?.get("leader_id") ?: team.firstOrNull()?.get("created_by")
            leaderId != null && leaderId == currentUserId
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedTeam(currentUserId)
            if (!cached.isNullOrBlank()) {
                try {
                    val details = com.marwadiuniversity.projam.model.StudentTeamDetails.fromJsonString(cached)
                    details.team.id == teamId && details.isLeader
                } catch (_: Exception) {
                    false
                }
            } else {
                false
            }
        }
    }
}
