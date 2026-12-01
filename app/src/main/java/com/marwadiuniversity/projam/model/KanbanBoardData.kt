package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class KanbanBoardData(
    val boardId: String,
    val teamId: String,
    val boardTitle: String = "Project Kanban Board",
    val tasks: List<KanbanTask> = emptyList()
) {
    val todoTasks: List<KanbanTask>
        get() = tasks.filter { it.taskStatus == TaskStatus.TODO }

    val inProgressTasks: List<KanbanTask>
        get() = tasks.filter { it.taskStatus == TaskStatus.IN_PROGRESS }

    val completedTasks: List<KanbanTask>
        get() = tasks.filter { it.taskStatus == TaskStatus.COMPLETED }

    fun toJsonObject(): JsonObject {
        return buildJsonObject {
            put("board_id", boardId)
            put("team_id", teamId)
            put("board_title", boardTitle)
            put("tasks", buildJsonArray {
                tasks.forEach { add(it.toJsonObject()) }
            })
        }
    }

    companion object {
        fun fromJsonObject(obj: JsonObject): KanbanBoardData {
            val tasksArray = obj["tasks"]?.jsonArray
            val taskList = tasksArray?.mapNotNull { el ->
                try {
                    KanbanTask.fromJsonObject(el.jsonObject)
                } catch (_: Exception) {
                    null
                }
            } ?: emptyList()

            return KanbanBoardData(
                boardId = obj["board_id"]?.jsonPrimitive?.content ?: "",
                teamId = obj["team_id"]?.jsonPrimitive?.content ?: "",
                boardTitle = obj["board_title"]?.jsonPrimitive?.content ?: "Project Kanban Board",
                tasks = taskList
            )
        }
    }
}
