package com.marwadiuniversity.projam.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class HodFacultyGuideDistribution(
    val facultyId: String,
    val facultyName: String,
    val department: String = "Computer Engineering",
    val designation: String = "Assistant Professor",
    val assignedTeamsCount: Int = 0,
    val maxTeamsCapacity: Int = 3,
    val availableCapacity: Int = 3,
    val isAtCapacity: Boolean = false,
    val isOverCapacity: Boolean = false,
    val isEligible: Boolean = true
) {
    val capacityStatusLabel: String
        get() = when {
            !isEligible -> "Inactive"
            isOverCapacity -> "Over Capacity ($assignedTeamsCount/$maxTeamsCapacity)"
            isAtCapacity -> "At Capacity ($assignedTeamsCount/$maxTeamsCapacity)"
            else -> "Available ($availableCapacity slots left)"
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("faculty_id", facultyId)
        put("faculty_name", facultyName)
        put("department", department)
        put("designation", designation)
        put("assigned_teams_count", assignedTeamsCount)
        put("max_teams_capacity", maxTeamsCapacity)
        put("available_capacity", availableCapacity)
        put("is_at_capacity", isAtCapacity)
        put("is_over_capacity", isOverCapacity)
        put("is_eligible", isEligible)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): HodFacultyGuideDistribution {
            val id = json["faculty_id"]?.jsonPrimitive?.contentOrNull
                ?: json["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val name = json["faculty_name"]?.jsonPrimitive?.contentOrNull
                ?: json["full_name"]?.jsonPrimitive?.contentOrNull ?: "Faculty Member"
            val maxTeams = json["max_teams_capacity"]?.jsonPrimitive?.intOrNull
                ?: json["max_teams"]?.jsonPrimitive?.intOrNull ?: 3
            val assigned = json["assigned_teams_count"]?.jsonPrimitive?.intOrNull ?: 0
            val available = json["available_capacity"]?.jsonPrimitive?.intOrNull ?: kotlin.math.max(0, maxTeams - assigned)

            return HodFacultyGuideDistribution(
                facultyId = id,
                facultyName = name,
                department = json["department"]?.jsonPrimitive?.contentOrNull ?: "Computer Engineering",
                designation = json["designation"]?.jsonPrimitive?.contentOrNull ?: "Assistant Professor",
                assignedTeamsCount = assigned,
                maxTeamsCapacity = maxTeams,
                availableCapacity = available,
                isAtCapacity = json["is_at_capacity"]?.jsonPrimitive?.booleanOrNull ?: (assigned >= maxTeams),
                isOverCapacity = json["is_over_capacity"]?.jsonPrimitive?.booleanOrNull ?: (assigned > maxTeams),
                isEligible = json["is_eligible"]?.jsonPrimitive?.booleanOrNull ?: true
            )
        }
    }
}

data class HodRecentActivityItem(
    val id: String,
    val activityType: String,
    val title: String,
    val description: String,
    val timestamp: String
) {
    val formattedTime: String
        get() {
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val cleanTimestamp = timestamp.substringBefore(".")
                val date = inputFormat.parse(cleanTimestamp) ?: Date()
                val outputFormat = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                outputFormat.format(date)
            } catch (_: Exception) {
                timestamp.take(16).replace("T", " ")
            }
        }

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("activity_type", activityType)
        put("title", title)
        put("description", description)
        put("timestamp", timestamp)
    }

    companion object {
        fun fromJsonObject(json: JsonObject): HodRecentActivityItem {
            return HodRecentActivityItem(
                id = json["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                activityType = json["activity_type"]?.jsonPrimitive?.contentOrNull ?: "activity",
                title = json["title"]?.jsonPrimitive?.contentOrNull ?: "Activity",
                description = json["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                timestamp = json["timestamp"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }
    }
}

data class HodDashboardOverview(
    val totalStudents: Int = 0,
    val totalFaculty: Int = 0,
    val totalActiveTeams: Int = 0,
    val totalActiveProjects: Int = 0,
    val totalAssignedGuides: Int = 0,
    val teamsWithoutGuide: Int = 0,
    val departmentName: String = "Computer Engineering",
    val activeAcademicPeriodName: String = "2025-26 Even Semester",
    val registeredStudentsInDept: Int = 0,
    val facultyInDept: Int = 0,
    val activeProjectsInDept: Int = 0,
    val guideDistribution: List<HodFacultyGuideDistribution> = emptyList(),
    val recentActivity: List<HodRecentActivityItem> = emptyList()
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("total_students", totalStudents)
        put("total_faculty", totalFaculty)
        put("total_active_teams", totalActiveTeams)
        put("total_active_projects", totalActiveProjects)
        put("total_assigned_guides", totalAssignedGuides)
        put("teams_without_guide", teamsWithoutGuide)
        put("department_name", departmentName)
        put("active_academic_period_name", activeAcademicPeriodName)
        put("registered_students_in_dept", registeredStudentsInDept)
        put("faculty_in_dept", facultyInDept)
        put("active_projects_in_dept", activeProjectsInDept)
        put("guide_distribution", buildJsonArray {
            guideDistribution.forEach { add(it.toJsonObject()) }
        })
        put("recent_activity", buildJsonArray {
            recentActivity.forEach { add(it.toJsonObject()) }
        })
    }

    companion object {
        fun fromJsonObject(json: JsonObject): HodDashboardOverview {
            val distList = mutableListOf<HodFacultyGuideDistribution>()
            (json["guide_distribution"] as? JsonArray)?.forEach { elem ->
                if (elem is JsonObject) {
                    distList.add(HodFacultyGuideDistribution.fromJsonObject(elem))
                }
            }

            val actList = mutableListOf<HodRecentActivityItem>()
            (json["recent_activity"] as? JsonArray)?.forEach { elem ->
                if (elem is JsonObject) {
                    actList.add(HodRecentActivityItem.fromJsonObject(elem))
                }
            }

            return HodDashboardOverview(
                totalStudents = json["total_students"]?.jsonPrimitive?.intOrNull ?: 0,
                totalFaculty = json["total_faculty"]?.jsonPrimitive?.intOrNull ?: 0,
                totalActiveTeams = json["total_active_teams"]?.jsonPrimitive?.intOrNull ?: 0,
                totalActiveProjects = json["total_active_projects"]?.jsonPrimitive?.intOrNull ?: 0,
                totalAssignedGuides = json["total_assigned_guides"]?.jsonPrimitive?.intOrNull ?: 0,
                teamsWithoutGuide = json["teams_without_guide"]?.jsonPrimitive?.intOrNull ?: 0,
                departmentName = json["department_name"]?.jsonPrimitive?.contentOrNull ?: "Computer Engineering",
                activeAcademicPeriodName = json["active_academic_period_name"]?.jsonPrimitive?.contentOrNull ?: "Current Term",
                registeredStudentsInDept = json["registered_students_in_dept"]?.jsonPrimitive?.intOrNull ?: 0,
                facultyInDept = json["faculty_in_dept"]?.jsonPrimitive?.intOrNull ?: 0,
                activeProjectsInDept = json["active_projects_in_dept"]?.jsonPrimitive?.intOrNull ?: 0,
                guideDistribution = distList,
                recentActivity = actList
            )
        }
    }
}
