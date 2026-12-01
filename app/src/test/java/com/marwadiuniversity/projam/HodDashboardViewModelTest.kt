package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.HodDashboardOverview
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import com.marwadiuniversity.projam.model.HodRecentActivityItem
import com.marwadiuniversity.projam.model.UserDirectoryItem
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.HodDashboardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HodDashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeHodRepository: FakeHodRepository
    private lateinit var viewModel: HodDashboardViewModel

    private val hodUser = UserProfile(
        id = "user_hod_1",
        name = "Prof. Ramesh Joshi",
        email = "ramesh.joshi@marwadieducation.edu.in",
        avatarUrl = null,
        role = UserRole.HOD,
        isProfileConfirmed = true
    )

    private val sampleOverview = HodDashboardOverview(
        totalStudents = 45,
        totalFaculty = 10,
        totalActiveTeams = 12,
        totalActiveProjects = 12,
        totalAssignedGuides = 8,
        teamsWithoutGuide = 4,
        departmentName = "Computer Engineering",
        activeAcademicPeriodName = "2025-26 Even Semester",
        registeredStudentsInDept = 45,
        facultyInDept = 10,
        activeProjectsInDept = 12,
        guideDistribution = listOf(
            HodFacultyGuideDistribution(
                facultyId = "fac_1",
                facultyName = "Dr. Rajesh Varma",
                department = "Computer Engineering",
                designation = "Associate Professor",
                assignedTeamsCount = 2,
                maxTeamsCapacity = 3,
                availableCapacity = 1,
                isAtCapacity = false,
                isOverCapacity = false,
                isEligible = true
            )
        ),
        recentActivity = listOf(
            HodRecentActivityItem(
                id = "act_1",
                activityType = "team_created",
                title = "Team Registered",
                description = "Team 'CyberShield' registered",
                timestamp = "2026-03-05T10:00:00Z"
            )
        )
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeAuthRepository = FakeAuthRepository()
        fakeAuthRepository.currentUser = hodUser
        fakeHodRepository = FakeHodRepository(initialOverview = sampleOverview)
        viewModel = HodDashboardViewModel(fakeAuthRepository, fakeHodRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialDashboardLoad_populatesMetricsCorrectly() = runTest(testDispatcher) {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse("Loading should complete", state.isLoading)
        assertNotNull("Overview should be loaded", state.overview)
        assertEquals(45, state.overview.totalStudents)
        assertEquals(10, state.overview.totalFaculty)
        assertEquals(12, state.overview.totalActiveTeams)
        assertEquals(8, state.overview.totalAssignedGuides)
        assertEquals(4, state.overview.teamsWithoutGuide)
        assertEquals("Computer Engineering", state.overview.departmentName)
        assertEquals("2025-26 Even Semester", state.overview.activeAcademicPeriodName)
        assertEquals(1, state.overview.guideDistribution.size)
        assertEquals(1, state.overview.recentActivity.size)
        assertEquals("user_hod_1", state.hodProfile?.id)
    }

    @Test
    fun testDashboardLoadFailure_setsErrorMessage() = runTest(testDispatcher) {
        fakeHodRepository.shouldFailOverview = true

        viewModel.loadDashboard()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("Network error"))

        // Clear error message
        viewModel.clearErrorMessage()
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun testSignOut_clearsSession() = runTest(testDispatcher) {
        var signedOut = false
        viewModel.signOut {
            signedOut = true
        }
        advanceUntilIdle()
        assertTrue("Callback should be invoked on sign out", signedOut)
    }
}

class FakeHodRepository(
    var initialOverview: HodDashboardOverview = HodDashboardOverview(),
    var initialDepartments: MutableList<Department> = mutableListOf(),
    var initialPeriods: MutableList<AcademicPeriod> = mutableListOf(),
    var initialFaculty: MutableList<HodFacultyGuideDistribution> = mutableListOf(),
    var initialUsers: MutableList<UserDirectoryItem> = mutableListOf()
) : HodRepository {

    var shouldFailOverview: Boolean = false
    var shouldFailDepartments: Boolean = false
    var shouldFailPeriods: Boolean = false
    var shouldFailFaculty: Boolean = false
    var shouldFailUsers: Boolean = false
    val realtimeFlow = MutableSharedFlow<String>(replay = 1)

    override suspend fun getHodDashboardOverview(): Result<HodDashboardOverview> {
        if (shouldFailOverview) return Result.failure(Exception("Network error fetching overview"))
        return Result.success(initialOverview)
    }

    override suspend fun getDepartments(query: String?): Result<List<Department>> {
        if (shouldFailDepartments) return Result.failure(Exception("Network error fetching departments"))
        var list = initialDepartments.toList()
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
        if (code.isBlank() || name.isBlank()) {
            return Result.failure(Exception("Department code and name are required"))
        }
        val existingIdx = initialDepartments.indexOfFirst { it.id == id }
        val dept = if (existingIdx != -1) {
            val updated = initialDepartments[existingIdx].copy(
                code = code,
                name = name,
                description = description,
                isActive = isActive
            )
            initialDepartments[existingIdx] = updated
            updated
        } else {
            val newDept = Department(
                id = id ?: "dept_${System.currentTimeMillis()}",
                code = code,
                name = name,
                description = description,
                isActive = isActive
            )
            initialDepartments.add(0, newDept)
            newDept
        }
        return Result.success(dept)
    }

    override suspend fun getAcademicPeriods(departmentId: String?): Result<List<AcademicPeriod>> {
        if (shouldFailPeriods) return Result.failure(Exception("Network error fetching periods"))
        return Result.success(initialPeriods.toList())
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
        if (name.isBlank() || code.isBlank() || startDate.isBlank() || endDate.isBlank()) {
            return Result.failure(Exception("All fields are required"))
        }
        if (endDate < startDate) {
            return Result.failure(Exception("End date must be on or after start date"))
        }
        if (isActive) {
            for (i in initialPeriods.indices) {
                initialPeriods[i] = initialPeriods[i].copy(isActive = false)
            }
        }
        val existingIdx = initialPeriods.indexOfFirst { it.id == id }
        val period = if (existingIdx != -1) {
            val updated = initialPeriods[existingIdx].copy(
                name = name,
                code = code,
                startDate = startDate,
                endDate = endDate,
                isActive = isActive
            )
            initialPeriods[existingIdx] = updated
            updated
        } else {
            val newPeriod = AcademicPeriod(
                id = id ?: "period_${System.currentTimeMillis()}",
                departmentId = departmentId,
                name = name,
                code = code,
                startDate = startDate,
                endDate = endDate,
                isActive = isActive
            )
            initialPeriods.add(0, newPeriod)
            newPeriod
        }
        return Result.success(period)
    }

    override suspend fun getFacultyDirectory(
        query: String?,
        department: String?
    ): Result<List<HodFacultyGuideDistribution>> {
        if (shouldFailFaculty) return Result.failure(Exception("Network error fetching faculty directory"))
        var list = initialFaculty.toList()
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
        val idx = initialFaculty.indexOfFirst { it.facultyId == facultyId }
        if (idx != -1) {
            val current = initialFaculty[idx]
            val updated = current.copy(
                maxTeamsCapacity = maxTeams,
                isEligible = isEligible,
                designation = designation ?: current.designation,
                department = department ?: current.department,
                availableCapacity = maxOf(0, maxTeams - current.assignedTeamsCount),
                isAtCapacity = current.assignedTeamsCount >= maxTeams,
                isOverCapacity = current.assignedTeamsCount > maxTeams
            )
            initialFaculty[idx] = updated
            return Result.success(updated)
        }
        return Result.failure(Exception("Faculty not found"))
    }

    override suspend fun getUserDirectory(
        query: String?,
        role: String?,
        department: String?,
        status: String?
    ): Result<List<UserDirectoryItem>> {
        if (shouldFailUsers) return Result.failure(Exception("Network error fetching user directory"))
        var list = initialUsers.toList()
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
        val idx = initialUsers.indexOfFirst { it.id == userId }
        if (idx != -1) {
            initialUsers[idx] = initialUsers[idx].copy(
                role = role,
                department = department,
                isProfileConfirmed = true
            )
        }
        return Result.success(Unit)
    }

    override fun observeHodRealtime(): Flow<String> = realtimeFlow.asSharedFlow()
}
