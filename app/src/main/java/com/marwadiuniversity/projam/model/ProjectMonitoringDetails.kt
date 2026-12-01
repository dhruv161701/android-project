package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

data class ProjectMonitoringDetails(
    val project: AssignedProject,
    val taskCards: List<KanbanTask> = emptyList(),
    val meetingRecords: List<MeetingRecord> = emptyList()
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("project", project.toJsonObject())
        put("task_cards", buildJsonArray {
            taskCards.forEach { add(it.toJsonObject()) }
        })
        put("meeting_records", buildJsonArray {
            meetingRecords.forEach { add(it.toJsonObject()) }
        })
    }

    companion object {
        fun fromJsonObject(json: JsonObject): ProjectMonitoringDetails {
            val projectJson = json["project"] as? JsonObject
            val project = projectJson?.let { AssignedProject.fromJsonObject(it) }
                ?: AssignedProject.fromJsonObject(json)

            val tasksArray = json["task_cards"] as? JsonArray
            val tasks = tasksArray?.mapNotNull { el ->
                (el as? JsonObject)?.let { KanbanTask.fromJsonObject(it) }
            }.orEmpty()

            val meetingsArray = json["meeting_records"] as? JsonArray
            val meetings = meetingsArray?.mapNotNull { el ->
                (el as? JsonObject)?.let { MeetingRecord.fromJsonObject(it) }
            }.orEmpty()

            return ProjectMonitoringDetails(
                project = project,
                taskCards = tasks,
                meetingRecords = meetings
            )
        }
    }
}
