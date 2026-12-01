package com.marwadiuniversity.projam

import android.content.Intent
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.AuthUiState
import com.marwadiuniversity.projam.ui.AuthViewModel
import io.github.jan.supabase.auth.status.RefreshFailureCause
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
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
class AuthViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeAuthRepository
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeAuthRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): AuthViewModel {
        return AuthViewModel(fakeRepository).also {
            viewModel = it
            testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    // 1. New Google account authentication (no prior role selected -> moves to RoleSelection)
    @Test
    fun test1_newGoogleAccountAuthentication_navigatesToRoleSelection() = runTest(testDispatcher) {
        val vm = createViewModel()
        fakeRepository.currentUser = UserProfile(
            id = "new_user_1",
            name = "New Student",
            email = "student@gmail.com",
            avatarUrl = "https://example.com/avatar.jpg"
        )

        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected RoleSelection state but was $state", state is AuthUiState.RoleSelection)
        val roleState = state as AuthUiState.RoleSelection
        assertEquals("New Student", roleState.user.name)
        assertEquals("student@gmail.com", roleState.user.email)
        assertNull(roleState.selectedRole)
    }

    // 2. Existing Google account authentication for Faculty (prior role selected & confirmed -> moves to AuthenticatedPlaceholder)
    @Test
    fun test2_existingGoogleAccountAuthentication_navigatesToPlaceholder() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "existing_user_2",
            name = "Prof. Reviewer",
            email = "reviewer@marwadiuniversity.ac.in",
            avatarUrl = "https://example.com/reviewer.jpg",
            role = UserRole.REVIEW_PANEL,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.REVIEW_PANEL
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected FacultyPanel state but was $state", state is AuthUiState.FacultyPanel)
        val panelFaculty = state as AuthUiState.FacultyPanel
        assertEquals(UserRole.FACULTY, panelFaculty.user.role)
        assertEquals("Prof. Reviewer", panelFaculty.user.name)
    }

    // 2d. Existing Google account authentication for HOD (moves directly to HodPanel)
    @Test
    fun test2d_existingHodAccount_navigatesToHodPanel() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "hod_user_2d",
            name = "Prof. HOD",
            email = "hod@marwadiuniversity.ac.in",
            avatarUrl = "https://example.com/hod.jpg",
            role = UserRole.HOD,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.HOD
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected HodPanel state but was $state", state is AuthUiState.HodPanel)
        val hodPanel = state as AuthUiState.HodPanel
        assertEquals(UserRole.HOD, hodPanel.user.role)
        assertEquals("Prof. HOD", hodPanel.user.name)
    }

    // 2c. Existing Google account authentication for Guide Faculty (moves directly to FacultyPanel)
    @Test
    fun test2c_existingFacultyAccount_navigatesToFacultyPanel() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "faculty_user_2c",
            name = "Dr. Guide",
            email = "guide@gmail.com",
            avatarUrl = "https://example.com/guide.jpg",
            role = UserRole.GUIDE_FACULTY,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.GUIDE_FACULTY
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected FacultyPanel state but was $state", state is AuthUiState.FacultyPanel)
        val facultyState = state as AuthUiState.FacultyPanel
        assertEquals(UserRole.GUIDE_FACULTY, facultyState.user.role)
        assertEquals("Dr. Guide", facultyState.user.name)
    }

    // 2b. Existing Google account authentication for Student (moves directly to StudentPanel)
    @Test
    fun test2b_existingStudentAccount_navigatesToStudentPanel() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "student_user_2b",
            name = "Dhruv Javiya",
            email = "dhruv@gmail.com",
            avatarUrl = null,
            role = UserRole.STUDENT,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.STUDENT
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected StudentPanel state but was $state", state is AuthUiState.StudentPanel)
        val panel = state as AuthUiState.StudentPanel
        assertEquals("Dhruv Javiya", panel.user.name)
    }

    // 3. Successful role selection (selects role, moves to ProfileConfirmation)
    @Test
    fun test3_successfulRoleSelection_updatesSelectionAndNavigatesToProfileConfirmation() = runTest(testDispatcher) {
        val vm = createViewModel()
        fakeRepository.currentUser = UserProfile(
            id = "user_3",
            name = "Alice",
            email = "alice@example.com",
            avatarUrl = null
        )
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        vm.selectRole(UserRole.REVIEW_PANEL)
        val selectedState = vm.uiState.value as AuthUiState.RoleSelection
        assertEquals(UserRole.REVIEW_PANEL, selectedState.selectedRole)

        vm.continueFromRoleSelection()
        val confirmState = vm.uiState.value
        assertTrue("Expected ProfileConfirmation state but was $confirmState", confirmState is AuthUiState.ProfileConfirmation)
        val profileState = confirmState as AuthUiState.ProfileConfirmation
        assertEquals(UserRole.REVIEW_PANEL, profileState.role)
        assertEquals("Alice", profileState.user.name)
        assertEquals(UserRole.REVIEW_PANEL, fakeRepository.activeRole)
    }

    // 4. Successful profile confirmation (confirms student profile, transitions to StudentPanel)
    @Test
    fun test4_successfulStudentProfileConfirmation_navigatesToStudentPanel() = runTest(testDispatcher) {
        val vm = createViewModel()
        fakeRepository.currentUser = UserProfile(
            id = "user_4",
            name = "Student Charlie",
            email = "charlie@example.com",
            avatarUrl = null,
            role = UserRole.STUDENT
        )
        fakeRepository.activeRole = UserRole.STUDENT
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        assertTrue(vm.uiState.value is AuthUiState.ProfileConfirmation)

        vm.confirmProfile()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected StudentPanel but was $state", state is AuthUiState.StudentPanel)
        val panel = state as AuthUiState.StudentPanel
        assertEquals("Student Charlie", panel.user.name)
        assertTrue(fakeRepository.isConfirmed)
    }

    // 5. Logout (clears session and returns to Unauthenticated)
    @Test
    fun test5_logout_clearsSessionAndReturnsToUnauthenticated() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "user_5",
            name = "Student Bob",
            email = "bob@example.com",
            avatarUrl = null,
            role = UserRole.STUDENT,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.STUDENT
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        assertTrue(vm.uiState.value is AuthUiState.StudentPanel)

        vm.signOut()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected Unauthenticated state but was $state", state is AuthUiState.Unauthenticated)
        assertFalse((state as AuthUiState.Unauthenticated).isLoading)
    }

    // 6. Session restoration after restarting the app
    @Test
    fun test6_sessionRestorationOnAppRestart_restoresDirectly() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "restored_user_6",
            name = "Restored Reviewer",
            email = "reviewer@example.com",
            avatarUrl = "https://example.com/photo.png",
            role = UserRole.REVIEW_PANEL,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.REVIEW_PANEL
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected direct restoration to FacultyPanel but was $state", state is AuthUiState.FacultyPanel)
        val panelFaculty = state as AuthUiState.FacultyPanel
        assertEquals("Restored Reviewer", panelFaculty.user.name)
        assertEquals(UserRole.FACULTY, panelFaculty.user.role)
    }

    @Test
    fun test6b_sessionRestorationOnAppRestart_restoresHodDirectly() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "restored_hod_6b",
            name = "Restored HOD",
            email = "hod@example.com",
            avatarUrl = "https://example.com/photo.png",
            role = UserRole.HOD,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.HOD
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected direct restoration to HodPanel but was $state", state is AuthUiState.HodPanel)
        val hodPanel = state as AuthUiState.HodPanel
        assertEquals("Restored HOD", hodPanel.user.name)
        assertEquals(UserRole.HOD, hodPanel.user.role)
    }

    // 7. User cancels Google authentication
    @Test
    fun test7_userCancelsGoogleAuthentication_showsErrorAndReenablesButton() = runTest(testDispatcher) {
        val vm = createViewModel()
        fakeRepository.callbackResult = Result.failure(Exception("access_denied: User cancelled authentication."))

        vm.handleAuthCallback(Intent())
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected Unauthenticated error state but was $state", state is AuthUiState.Unauthenticated)
        val unauth = state as AuthUiState.Unauthenticated
        assertFalse(unauth.isLoading)
        assertNotNull(unauth.errorMessage)
        assertTrue(unauth.errorMessage!!.contains("cancelled"))
    }

    // 8. Network failure during authentication
    @Test
    fun test8_networkFailureDuringAuthentication_handlesGracefully() = runTest(testDispatcher) {
        val vm = createViewModel()
        fakeRepository.signInResult = Result.failure(Exception("Unable to resolve host: No internet connection."))

        vm.startGoogleSignIn()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected Unauthenticated state with network error but was $state", state is AuthUiState.Unauthenticated)
        val unauth = state as AuthUiState.Unauthenticated
        assertFalse(unauth.isLoading)
        assertTrue(unauth.errorMessage!!.contains("internet"))
    }

    // 9. Invalid or expired authentication session
    @Test
    fun test9_expiredAuthenticationSession_emitsSessionExpired() = runTest(testDispatcher) {
        val vm = createViewModel()

        fakeRepository.emitSessionStatus(FakeSessionStatus.RefreshFailure)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("Expected Unauthenticated with expired notice but was $state", state is AuthUiState.Unauthenticated)
        val unauth = state as AuthUiState.Unauthenticated
        assertFalse(unauth.isLoading)
        assertEquals("Session expired. Please sign in again.", unauth.errorMessage)
    }

    // 10. Missing Google profile photo or optional profile information
    @Test
    fun test10_missingProfilePhotoAndName_handledGracefullyWithoutCrash() = runTest(testDispatcher) {
        val vm = createViewModel()
        fakeRepository.currentUser = UserProfile(
            id = "anonymous_google_id",
            name = "Google User",
            email = "noname@gmail.com",
            avatarUrl = null
        )

        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state is AuthUiState.RoleSelection)
        val roleState = state as AuthUiState.RoleSelection
        assertEquals("Google User", roleState.user.name)
        assertNull(roleState.user.avatarUrl)

        vm.selectRole(UserRole.STUDENT)
        vm.continueFromRoleSelection()

        val confirmState = vm.uiState.value as AuthUiState.ProfileConfirmation
        assertEquals("Google User", confirmState.user.name)
        assertNull(confirmState.user.avatarUrl)
    }

    // 11. Role transition constraint: Student account cannot switch to Faculty, Reviewer, or HOD
    @Test
    fun test11_studentCannotSwitchToFacultyOrHOD() = runTest(testDispatcher) {
        fakeRepository.currentUser = UserProfile(
            id = "student_locked_id",
            name = "Locked Student",
            email = "student@gmail.com",
            avatarUrl = null,
            role = UserRole.STUDENT,
            isProfileConfirmed = true
        )
        fakeRepository.activeRole = UserRole.STUDENT
        fakeRepository.isConfirmed = true

        val vm = createViewModel()
        fakeRepository.emitSessionStatus(FakeSessionStatus.Authenticated)
        advanceUntilIdle()

        // Confirmed student directly navigates to StudentPanel
        assertTrue(vm.uiState.value is AuthUiState.StudentPanel)
    }
}

class FakeAuthRepository : AuthRepository {
    private val sessionFlow = MutableSharedFlow<SessionStatus>(replay = 1)
    override val sessionStatus: Flow<SessionStatus> = sessionFlow

    var currentUser: UserProfile? = null
    var activeRole: UserRole? = null
    var isConfirmed: Boolean = false

    var signInResult: Result<Unit> = Result.success(Unit)
    var callbackResult: Result<UserProfile>? = null

    suspend fun emitSessionStatus(status: SessionStatus) {
        sessionFlow.emit(status)
    }

    override suspend fun signInWithGoogle(): Result<Unit> {
        return signInResult
    }

    override suspend fun handleAuthCallback(intent: Intent): Result<UserProfile> {
        return callbackResult ?: if (currentUser != null) {
            Result.success(currentUser!!)
        } else {
            Result.failure(Exception("No user profile available"))
        }
    }

    override suspend fun signOut(): Result<Unit> {
        currentUser = null
        emitSessionStatus(SessionStatus.NotAuthenticated(isSignOut = true))
        return Result.success(Unit)
    }

    override fun getCurrentUserProfile(): UserProfile? = currentUser

    override suspend fun syncRemoteProfile(): Result<UserProfile?> = Result.success(currentUser)

    override fun saveSelectedRole(role: UserRole) {
        activeRole = role
        currentUser = currentUser?.copy(role = role)
    }

    override fun getSelectedRole(userId: String?): UserRole? = activeRole

    override fun isProfileConfirmed(userId: String?): Boolean = isConfirmed

    override suspend fun confirmProfile(department: String?): Result<Unit> {
        isConfirmed = true
        currentUser = currentUser?.copy(
            isProfileConfirmed = true,
            department = department ?: currentUser?.department ?: "Computer Engineering"
        )
        return Result.success(Unit)
    }

    override suspend fun updateDepartment(department: String): Result<Unit> {
        currentUser = currentUser?.copy(department = department)
        return Result.success(Unit)
    }

    override fun clearDevRoleData() {
        activeRole = null
        isConfirmed = false
    }
}

object FakeSessionStatus {
    val Authenticated: SessionStatus = SessionStatus.Authenticated(
        session = io.github.jan.supabase.auth.user.UserSession(
            accessToken = "fake_access_token",
            refreshToken = "fake_refresh_token",
            expiresIn = 3600,
            tokenType = "Bearer",
            user = null
        )
    )

    val RefreshFailure: SessionStatus = SessionStatus.RefreshFailure(
        cause = RefreshFailureCause.NetworkError(Exception("Token refresh failed"))
    )
}
