package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.TeamGuideStatus
import kotlinx.coroutines.flow.Flow

interface GuideRepository {

    suspend fun getEligibleFaculty(
        department: String? = null,
        query: String? = null
    ): Result<List<FacultyMember>>

    suspend fun getTeamGuideStatus(teamId: String): Result<TeamGuideStatus>

    suspend fun sendGuideRequest(
        teamId: String,
        facultyId: String,
        message: String? = null
    ): Result<GuideRequest>

    suspend fun cancelGuideRequest(requestId: String): Result<Unit>

    suspend fun getFacultyGuideRequests(
        statusFilter: String? = null
    ): Result<List<GuideRequest>>

    suspend fun respondToGuideRequest(
        requestId: String,
        action: String,
        remarks: String? = null
    ): Result<GuideRequest>

    fun observeGuideRealtime(): Flow<String>
}
