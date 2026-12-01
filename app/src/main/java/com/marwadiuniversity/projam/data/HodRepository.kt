package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.HodDashboardOverview
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import com.marwadiuniversity.projam.model.UserDirectoryItem
import kotlinx.coroutines.flow.Flow

interface HodRepository {

    suspend fun getHodDashboardOverview(): Result<HodDashboardOverview>

    suspend fun getDepartments(query: String? = null): Result<List<Department>>

    suspend fun upsertDepartment(
        id: String? = null,
        code: String,
        name: String,
        description: String? = null,
        isActive: Boolean = true
    ): Result<Department>

    suspend fun getAcademicPeriods(departmentId: String? = null): Result<List<AcademicPeriod>>

    suspend fun upsertAcademicPeriod(
        id: String? = null,
        departmentId: String? = null,
        name: String,
        code: String,
        startDate: String,
        endDate: String,
        isActive: Boolean = false
    ): Result<AcademicPeriod>

    suspend fun getFacultyDirectory(
        query: String? = null,
        department: String? = null
    ): Result<List<HodFacultyGuideDistribution>>

    suspend fun updateFacultyGuideCapacity(
        facultyId: String,
        maxTeams: Int,
        isEligible: Boolean = true,
        designation: String? = null,
        department: String? = null
    ): Result<HodFacultyGuideDistribution>

    suspend fun getUserDirectory(
        query: String? = null,
        role: String? = null,
        department: String? = null,
        status: String? = null
    ): Result<List<UserDirectoryItem>>

    suspend fun updateUserRoleAndDepartment(
        userId: String,
        role: String,
        department: String
    ): Result<Unit>

    fun observeHodRealtime(): Flow<String>
}
