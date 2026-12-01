package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.KanbanBoardData
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import com.marwadiuniversity.projam.model.TeamMember
import io.github.jan.supabase.SupabaseClient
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

class KanbanRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : KanbanRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _taskChangesFlow = MutableSharedFlow<KanbanTask>(extraBufferCapacity = 64)
    private val _boardUpdatesFlow = MutableSharedFlow<String>(extraBufferCapacity = 16)

    init {
        setupRealtimeSubscription()
    }

    private fun setupRealtimeSubscription() {
        repositoryScope.launch {
            try {
                val channel = client.channel("projam_kanban_realtime")
                val taskFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "task_cards"
                }

                taskFlow.onEach { action ->
                    when (action) {
                        is PostgresAction.Insert -> {
                            val task = KanbanTask.fromJsonObject(action.record)
                            _taskChangesFlow.tryEmit(task)
                            _boardUpdatesFlow.tryEmit("task_created")
                        }
                        is PostgresAction.Update -> {
                            val task = KanbanTask.fromJsonObject(action.record)
                            _taskChangesFlow.tryEmit(task)
                            _boardUpdatesFlow.tryEmit("task_updated")
                        }
                        is PostgresAction.Delete -> {
                            _boardUpdatesFlow.tryEmit("task_deleted")
                        }
                        else -> Unit
                    }
                }.catch {
                    // Suppress channel disconnect errors
                }.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Offline fallback
            }
        }
    }

    override fun observeTaskChanges(teamId: String): Flow<KanbanTask> =
        _taskChangesFlow.asSharedFlow()

    override fun observeBoardUpdates(): Flow<String> =
        _boardUpdatesFlow.asSharedFlow()

    override suspend fun getTeamMembers(teamId: String): Result<List<TeamMember>> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_team_members",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            val jsonArray = Json.parseToJsonElement(response.data).jsonArray
            val members = jsonArray.map { TeamMember.fromJsonObject(it.jsonObject) }
            Result.success(members)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getKanbanBoard(teamId: String): Result<KanbanBoardData> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_team_kanban_board",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            val jsonElement = Json.parseToJsonElement(response.data)
            val boardData = KanbanBoardData.fromJsonObject(jsonElement.jsonObject)

            // Cache tasks locally for offline viewing
            val tasksJson = buildJsonArray {
                boardData.tasks.forEach { add(it.toJsonObject()) }
            }.toString()
            devRolePreferences.saveCachedTasks(teamId, tasksJson)

            Result.success(boardData)
        } catch (e: Exception) {
            val cachedTasksJson = devRolePreferences.getCachedTasks(teamId)
            if (!cachedTasksJson.isNullOrBlank()) {
                try {
                    val arr = Json.parseToJsonElement(cachedTasksJson).jsonArray
                    val tasks = arr.mapNotNull {
                        try { KanbanTask.fromJsonObject(it.jsonObject) } catch (_: Exception) { null }
                    }
                    val boardData = KanbanBoardData(
                        boardId = "board_$teamId",
                        teamId = teamId,
                        boardTitle = "Project Kanban Board",
                        tasks = tasks
                    )
                    Result.success(boardData)
                } catch (_: Exception) {
                    Result.failure(e)
                }
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun createKanbanTask(
        teamId: String,
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ): Result<KanbanTask> {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Task title is required."))
        }

        return try {
            val response = client.postgrest.rpc(
                function = "create_kanban_task",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                    put("p_title", trimmedTitle)
                    put("p_description", description?.trim()?.ifEmpty { null })
                    put("p_assigned_to", assignedTo)
                    put("p_priority", priority.technicalName)
                    put("p_due_date", dueDate)
                    put("p_status", status.technicalName)
                }
            )
            val jsonElement = Json.parseToJsonElement(response.data)
            val createdTask = KanbanTask.fromJsonObject(jsonElement.jsonObject)

            _taskChangesFlow.tryEmit(createdTask)
            _boardUpdatesFlow.tryEmit("task_created")
            Result.success(createdTask)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateKanbanTask(
        taskId: String,
        teamId: String,
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ): Result<KanbanTask> {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Task title is required."))
        }

        return try {
            val response = client.postgrest.rpc(
                function = "update_kanban_task",
                parameters = buildJsonObject {
                    put("p_task_id", taskId)
                    put("p_title", trimmedTitle)
                    put("p_description", description?.trim()?.ifEmpty { null })
                    put("p_assigned_to", assignedTo)
                    put("p_priority", priority.technicalName)
                    put("p_due_date", dueDate)
                    put("p_status", status.technicalName)
                }
            )
            val jsonElement = Json.parseToJsonElement(response.data)
            val updatedTask = KanbanTask.fromJsonObject(jsonElement.jsonObject)

            _taskChangesFlow.tryEmit(updatedTask)
            _boardUpdatesFlow.tryEmit("task_updated")
            Result.success(updatedTask)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateTaskStatus(
        taskId: String,
        teamId: String,
        newStatus: TaskStatus
    ): Result<KanbanTask> {
        return try {
            val response = client.postgrest.rpc(
                function = "update_task_status",
                parameters = buildJsonObject {
                    put("p_task_id", taskId)
                    put("p_status", newStatus.technicalName)
                }
            )
            val jsonElement = Json.parseToJsonElement(response.data)
            val updatedTask = KanbanTask.fromJsonObject(jsonElement.jsonObject)

            _taskChangesFlow.tryEmit(updatedTask)
            _boardUpdatesFlow.tryEmit("task_status_changed")
            Result.success(updatedTask)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteTask(taskId: String, teamId: String): Result<Unit> {
        return try {
            client.postgrest.rpc(
                function = "delete_kanban_task",
                parameters = buildJsonObject {
                    put("p_task_id", taskId)
                }
            )
            _boardUpdatesFlow.tryEmit("task_deleted")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
