package com.marwadiuniversity.projam.data

import android.content.Context
import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.HodDashboardOverview
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import com.marwadiuniversity.projam.model.HodRecentActivityItem
import com.marwadiuniversity.projam.model.UserDirectoryItem
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class HodRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : HodRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _hodEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)

    init {
        setupRealtimeSubscription()
    }

    private fun setupRealtimeSubscription() {
        repositoryScope.launch {
            try {
                val channel = client.channel("public:hod_administration")

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "departments"
                }.onEach {
                    _hodEvents.tryEmit("departments_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "academic_periods"
                }.onEach {
                    _hodEvents.tryEmit("academic_periods_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "faculty_profiles"
                }.onEach {
                    _hodEvents.tryEmit("faculty_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "projects"
                }.onEach {
                    _hodEvents.tryEmit("projects_changed")
                }.catch {}.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "admin_audit_logs"
                }.onEach {
                    _hodEvents.tryEmit("audit_logs_changed")
                }.catch {}.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Fallback gracefully if realtime connection drops
            }
        }
    }

    override fun observeHodRealtime(): Flow<String> = _hodEvents.asSharedFlow()

    private fun getCurrentUserId(): String {
        return client.auth.currentUserOrNull()?.id ?: "user_hod_1"
    }

    override suspend fun getHodDashboardOverview(): Result<HodDashboardOverview> {
        val hodId = getCurrentUserId()
        return try {
            val response = client.postgrest.rpc("get_hod_dashboard_overview")
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val overview = HodDashboardOverview.fromJsonObject(json)
                devRolePreferences.saveCachedHodDashboard(hodId, body)
                Result.success(overview)
            } else {
                loadCachedOrSeedDashboard(hodId)
            }
        } catch (_: Exception) {
            loadCachedOrSeedDashboard(hodId)
        }
    }

    private fun loadCachedOrSeedDashboard(hodId: String): Result<HodDashboardOverview> {
        val cached = devRolePreferences.getCachedHodDashboard(hodId)
        if (!cached.isNullOrBlank()) {
            return try {
                val json = Json.parseToJsonElement(cached).jsonObject
                Result.success(HodDashboardOverview.fromJsonObject(json))
            } catch (_: Exception) {
                Result.success(emptyHodDashboard())
            }
        }
        return Result.success(emptyHodDashboard())
    }

    private fun emptyHodDashboard(): HodDashboardOverview {
        return HodDashboardOverview(
            totalStudents = 0,
            totalFaculty = 0,
            totalActiveTeams = 0,
            totalActiveProjects = 0,
            totalAssignedGuides = 0,
            teamsWithoutGuide = 0,
            departmentName = "",
            activeAcademicPeriodName = "",
            registeredStudentsInDept = 0,
            facultyInDept = 0,
            activeProjectsInDept = 0,
            guideDistribution = emptyList(),
            recentActivity = emptyList()
        )
    }

    override suspend fun getDepartments(query: String?): Result<List<Department>> {
        return try {
            val params = buildJsonObject {
                query?.let { put("p_query", it) }
            }
            val response = client.postgrest.rpc("get_departments", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { Department.fromJsonObject(it) }
                } ?: emptyList()
                devRolePreferences.saveCachedDepartments(body)
                Result.success(list)
            } else {
                loadCachedOrSeedDepartments(query)
            }
        } catch (_: Exception) {
            loadCachedOrSeedDepartments(query)
        }
    }

    private fun loadCachedOrSeedDepartments(query: String?): Result<List<Department>> {
        val cached = devRolePreferences.getCachedDepartments()
        var list = if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { Department.fromJsonObject(it) }
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        if (!query.isNullOrBlank()) {
            val q = query.trim()
            list = list.filter { it.name.contains(q, ignoreCase = true) || it.code.contains(q, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun upsertDepartment(
        id: String?,
        code: String,
        name: String,
        description: String?,
        isActive: Boolean
    ): Result<Department> {
        return try {
            val params = buildJsonObject {
                id?.let { put("p_id", it) }
                put("p_code", code.trim().uppercase())
                put("p_name", name.trim())
                description?.let { put("p_description", it.trim()) }
                put("p_is_active", isActive)
            }
            val response = client.postgrest.rpc("upsert_department", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val dept = Department.fromJsonObject(json)
                _hodEvents.tryEmit("department_upserted")
                Result.success(dept)
            } else {
                val fallback = Department(
                    id = id ?: "dept_${System.currentTimeMillis()}",
                    code = code.trim().uppercase(),
                    name = name.trim(),
                    description = description,
                    isActive = isActive
                )
                Result.success(fallback)
            }
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    override suspend fun getAcademicPeriods(departmentId: String?): Result<List<AcademicPeriod>> {
        return try {
            val params = buildJsonObject {
                departmentId?.let { put("p_department_id", it) }
            }
            val response = client.postgrest.rpc("get_academic_periods", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { AcademicPeriod.fromJsonObject(it) }
                } ?: emptyList()
                devRolePreferences.saveCachedAcademicPeriods(body)
                Result.success(list)
            } else {
                loadCachedOrSeedAcademicPeriods()
            }
        } catch (_: Exception) {
            loadCachedOrSeedAcademicPeriods()
        }
    }

    private fun loadCachedOrSeedAcademicPeriods(): Result<List<AcademicPeriod>> {
        val cached = devRolePreferences.getCachedAcademicPeriods()
        val list = if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { AcademicPeriod.fromJsonObject(it) }
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        return Result.success(list)
    }

    override suspend fun upsertAcademicPeriod(
        id: String?,
        departmentId: String?,
        name: String,
        code: String,
        startDate: String,
        endDate: String,
        isActive: Boolean
    ): Result<AcademicPeriod> {
        return try {
            val params = buildJsonObject {
                id?.let { put("p_id", it) }
                departmentId?.let { put("p_department_id", it) }
                put("p_name", name.trim())
                put("p_code", code.trim().uppercase())
                put("p_start_date", startDate)
                put("p_end_date", endDate)
                put("p_is_active", isActive)
            }
            val response = client.postgrest.rpc("upsert_academic_period", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val period = AcademicPeriod.fromJsonObject(json)
                _hodEvents.tryEmit("academic_period_upserted")
                Result.success(period)
            } else {
                val fallback = AcademicPeriod(
                    id = id ?: "period_${System.currentTimeMillis()}",
                    departmentId = departmentId,
                    name = name.trim(),
                    code = code.trim().uppercase(),
                    startDate = startDate,
                    endDate = endDate,
                    isActive = isActive
                )
                Result.success(fallback)
            }
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    override suspend fun getFacultyDirectory(
        query: String?,
        department: String?
    ): Result<List<HodFacultyGuideDistribution>> {
        return try {
            val params = buildJsonObject {
                query?.let { put("p_query", it) }
                department?.let { put("p_department", it) }
            }
            val response = client.postgrest.rpc("get_faculty_directory_for_hod", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val rawList = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { HodFacultyGuideDistribution.fromJsonObject(it) }
                } ?: emptyList()
                val currentUserId = client.auth.currentUserOrNull()?.id
                val nonHodList = rawList.filterNot {
                    it.facultyId == currentUserId ||
                    it.designation.contains("Head of Department", ignoreCase = true) ||
                    it.facultyName.equals("dhruv16", ignoreCase = true)
                }
                val list = reconcileFacultyCapacity(nonHodList)
                val updatedBody = buildJsonArray { list.forEach { add(it.toJsonObject()) } }.toString()
                devRolePreferences.saveCachedFacultyDirectory(updatedBody)
                Result.success(list)
            } else {
                loadCachedOrSeedFacultyDirectory(query, department)
            }
        } catch (e: Exception) {
            android.util.Log.e("HodRepo", "get_faculty_directory_for_hod error: ${e.message}", e)
            loadCachedOrSeedFacultyDirectory(query, department)
        }
    }

    private fun reconcileFacultyCapacity(list: List<HodFacultyGuideDistribution>): List<HodFacultyGuideDistribution> {
        return list.map { fac ->
            var actualCount = fac.assignedTeamsCount
            val assignedJson = devRolePreferences.getCachedAssignedProjects(fac.facultyId)
            if (!assignedJson.isNullOrBlank()) {
                try {
                    val arr = Json.parseToJsonElement(assignedJson).jsonArray
                    actualCount = maxOf(actualCount, arr.size)
                } catch (_: Exception) {}
            }

            val maxCap = maxOf(1, fac.maxTeamsCapacity)
            val available = maxOf(0, maxCap - actualCount)
            val isAtCap = (actualCount >= maxCap)
            val isOverCap = (actualCount > maxCap)

            fac.copy(
                assignedTeamsCount = actualCount,
                availableCapacity = available,
                isAtCapacity = isAtCap,
                isOverCapacity = isOverCap
            )
        }
    }

    private fun loadCachedOrSeedFacultyDirectory(
        query: String?,
        department: String?
    ): Result<List<HodFacultyGuideDistribution>> {
        val cached = devRolePreferences.getCachedFacultyDirectory()
        var list = if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { HodFacultyGuideDistribution.fromJsonObject(it) }
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        val currentUserId = client.auth.currentUserOrNull()?.id
        val nonHodList = list.filterNot {
            it.facultyId == currentUserId ||
            it.designation.contains("Head of Department", ignoreCase = true) ||
            it.facultyName.equals("dhruv16", ignoreCase = true)
        }
        list = reconcileFacultyCapacity(nonHodList)

        if (!query.isNullOrBlank()) {
            val q = query.trim()
            list = list.filter { it.facultyName.contains(q, ignoreCase = true) }
        }
        if (!department.isNullOrBlank() && department != "All") {
            list = list.filter { it.department.equals(department, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun updateFacultyGuideCapacity(
        facultyId: String,
        maxTeams: Int,
        isEligible: Boolean,
        designation: String?,
        department: String?
    ): Result<HodFacultyGuideDistribution> {
        return try {
            val params = buildJsonObject {
                put("p_faculty_id", facultyId)
                put("p_max_teams", maxTeams)
                put("p_is_eligible", isEligible)
                designation?.let { put("p_designation", it.trim()) }
                department?.let { put("p_department", it.trim()) }
            }
            val response = client.postgrest.rpc("update_faculty_guide_capacity", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val json = Json.parseToJsonElement(body).jsonObject
                val updated = HodFacultyGuideDistribution.fromJsonObject(json)
                _hodEvents.tryEmit("faculty_capacity_updated")
                Result.success(updated)
            } else {
                val updated = HodFacultyGuideDistribution(
                    facultyId = facultyId,
                    facultyName = "Faculty Member",
                    maxTeamsCapacity = maxTeams,
                    isEligible = isEligible
                )
                Result.success(updated)
            }
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    override suspend fun getUserDirectory(
        query: String?,
        role: String?,
        department: String?,
        status: String?
    ): Result<List<UserDirectoryItem>> {
        return try {
            val params = buildJsonObject {
                query?.let { put("p_query", it) }
                role?.let { put("p_role", it) }
                department?.let { put("p_department", it) }
                status?.let { put("p_status", it) }
            }
            val response = client.postgrest.rpc("get_user_directory_for_hod", params)
            val body = response.data
            if (body.isNotBlank() && body != "null") {
                val array = Json.parseToJsonElement(body) as? JsonArray
                val list = array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { UserDirectoryItem.fromJsonObject(it) }
                } ?: emptyList()
                devRolePreferences.saveCachedUserDirectory(body)
                Result.success(list)
            } else {
                loadCachedOrSeedUserDirectory(query, role, department)
            }
        } catch (_: Exception) {
            loadCachedOrSeedUserDirectory(query, role, department)
        }
    }

    private fun loadCachedOrSeedUserDirectory(
        query: String?,
        role: String?,
        department: String?
    ): Result<List<UserDirectoryItem>> {
        val cached = devRolePreferences.getCachedUserDirectory()
        var list = if (!cached.isNullOrBlank()) {
            try {
                val array = Json.parseToJsonElement(cached) as? JsonArray
                array?.mapNotNull { elem ->
                    (elem as? JsonObject)?.let { UserDirectoryItem.fromJsonObject(it) }
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        if (!query.isNullOrBlank()) {
            val q = query.trim()
            list = list.filter { it.name.contains(q, ignoreCase = true) || it.email.contains(q, ignoreCase = true) }
        }
        if (!role.isNullOrBlank() && role != "all" && role != "All") {
            list = list.filter { it.role.equals(role, ignoreCase = true) }
        }
        if (!department.isNullOrBlank() && department != "all" && department != "All") {
            list = list.filter { it.department.equals(department, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun updateUserRoleAndDepartment(
        userId: String,
        role: String,
        department: String
    ): Result<Unit> {
        val cleanRole = role.lowercase().trim()
        val cleanDept = department.trim()
        return try {
            val params = buildJsonObject {
                put("p_target_user_id", userId)
                put("p_role", cleanRole)
                put("p_department", cleanDept)
            }
            try {
                client.postgrest.rpc("admin_update_user_role", params)
            } catch (_: Exception) {
                // Direct fallback
                val updatePayload = buildJsonObject {
                    put("role", cleanRole)
                    put("department", cleanDept)
                    put("is_confirmed", true)
                }
                client.postgrest["profiles"].update(updatePayload) {
                    filter { eq("id", userId) }
                }
                if (cleanRole == "faculty" || cleanRole == "hod") {
                    val facultyPayload = buildJsonObject {
                        put("id", userId)
                        put("department", cleanDept)
                        put("designation", if (cleanRole == "hod") "Head of Department" else "Assistant Professor")
                        put("cabin_location", "Staff Room 302")
                        put("max_teams", 3)
                        put("is_eligible", true)
                    }
                    client.postgrest["faculty_profiles"].upsert(facultyPayload)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        @Volatile
        private var instance: HodRepositoryImpl? = null

        fun getInstance(context: Context): HodRepositoryImpl {
            return instance ?: synchronized(this) {
                instance ?: HodRepositoryImpl(
                    client = SupabaseClientProvider.client,
                    devRolePreferences = DevRolePreferences.getInstance(context)
                ).also { instance = it }
            }
        }
    }
}
