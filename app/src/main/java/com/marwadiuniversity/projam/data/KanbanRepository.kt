package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.KanbanBoardData
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import kotlinx.coroutines.flow.Flow

interface KanbanRepository {
    suspend fun getKanbanBoard(teamId: String): Result<KanbanBoardData>

    suspend fun createKanbanTask(
        teamId: String,
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ): Result<KanbanTask>

    suspend fun updateKanbanTask(
        taskId: String,
        teamId: String,
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ): Result<KanbanTask>

    suspend fun updateTaskStatus(
        taskId: String,
        teamId: String,
        newStatus: TaskStatus
    ): Result<KanbanTask>

    suspend fun deleteTask(taskId: String, teamId: String): Result<Unit>

    fun observeTaskChanges(teamId: String): Flow<KanbanTask>

    fun observeBoardUpdates(): Flow<String>

    suspend fun getTeamMembers(teamId: String): Result<List<com.marwadiuniversity.projam.model.TeamMember>> =
        Result.success(emptyList())
}
