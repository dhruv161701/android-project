package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.AssignedProject
import com.marwadiuniversity.projam.model.FacultyDashboardOverview
import com.marwadiuniversity.projam.model.MeetingRecord
import com.marwadiuniversity.projam.model.ProjectMonitoringDetails
import kotlinx.coroutines.flow.Flow

interface FacultyRepository {

    suspend fun getFacultyDashboardOverview(): Result<FacultyDashboardOverview>

    suspend fun getAssignedProjects(
        query: String? = null,
        status: String? = null
    ): Result<List<AssignedProject>>

    suspend fun getProjectMonitoringDetails(projectId: String): Result<ProjectMonitoringDetails>

    suspend fun getTeamMeetingRecords(teamId: String): Result<List<MeetingRecord>>

    suspend fun createMeetingRecord(
        teamId: String,
        meetingDateIso: String,
        notes: String
    ): Result<MeetingRecord>

    suspend fun updateMeetingRecord(
        recordId: String,
        meetingDateIso: String,
        notes: String
    ): Result<MeetingRecord>

    suspend fun deleteMeetingRecord(recordId: String): Result<Unit>

    fun observeFacultyRealtime(teamId: String? = null): Flow<String>
}
