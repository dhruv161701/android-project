package com.marwadiuniversity.projam.ui

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.model.UserRole
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Initializing)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var awaitingBrowserCallback = false

    init {
        observeSession()
    }

    private fun observeSession() {
        viewModelScope.launch {
            authRepository.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        awaitingBrowserCallback = false
                        resolveAuthenticatedUser()
                    }
                    is SessionStatus.NotAuthenticated -> {
                        awaitingBrowserCallback = false
                        _uiState.value = AuthUiState.Unauthenticated(isLoading = false)
                    }
                    SessionStatus.Initializing -> {
                        _uiState.value = AuthUiState.Initializing
                    }
                    is SessionStatus.RefreshFailure -> {
                        awaitingBrowserCallback = false
                        _uiState.value = AuthUiState.Unauthenticated(
                            isLoading = false,
                            errorMessage = "Session expired. Please sign in again."
                        )
                    }
                }
            }
        }
    }

    private fun resolveAuthenticatedUser() {
        viewModelScope.launch {
            authRepository.syncRemoteProfile()

            val profile = authRepository.getCurrentUserProfile()
            if (profile == null) {
                _uiState.value = AuthUiState.Unauthenticated(
                    isLoading = false,
                    errorMessage = "Failed to load user profile."
                )
                return@launch
            }

            val savedRole = authRepository.getSelectedRole(profile.id)
            val isConfirmed = authRepository.isProfileConfirmed(profile.id)

            _uiState.value = when {
                (savedRole == UserRole.STUDENT) && isConfirmed -> {
                    AuthUiState.StudentPanel(profile.copy(role = savedRole))
                }
                (savedRole == UserRole.FACULTY) && isConfirmed -> {
                    AuthUiState.FacultyPanel(profile.copy(role = savedRole))
                }
                (savedRole == UserRole.HOD) && isConfirmed -> {
                    AuthUiState.HodPanel(profile.copy(role = savedRole))
                }
                (savedRole != null) && isConfirmed -> {
                    AuthUiState.AuthenticatedPlaceholder(profile.copy(role = savedRole), savedRole)
                }
                savedRole != null -> {
                    AuthUiState.ProfileConfirmation(profile.copy(role = savedRole), savedRole)
                }
                else -> {
                    AuthUiState.RoleSelection(profile, null)
                }
            }
        }
    }

    fun startGoogleSignIn() {
        val currentState = _uiState.value
        if (currentState is AuthUiState.Unauthenticated && currentState.isLoading) {
            return // Prevent duplicate requests
        }

        _uiState.value = AuthUiState.Unauthenticated(isLoading = true, errorMessage = null)
        awaitingBrowserCallback = true

        viewModelScope.launch {
            val result = authRepository.signInWithGoogle()
            result.onFailure { exception ->
                awaitingBrowserCallback = false
                _uiState.value = AuthUiState.Unauthenticated(
                    isLoading = false,
                    errorMessage = exception.localizedMessage ?: "Unable to initiate Google Sign-In"
                )
            }
        }
    }

    fun handleAuthCallback(intent: Intent) {
        _uiState.value = AuthUiState.Unauthenticated(isLoading = true, errorMessage = null)
        awaitingBrowserCallback = false

        viewModelScope.launch {
            val result = authRepository.handleAuthCallback(intent)
            result.onSuccess { profile ->
                val savedRole = authRepository.getSelectedRole(profile.id)
                val isConfirmed = authRepository.isProfileConfirmed(profile.id)
                _uiState.value = when {
                    (savedRole == UserRole.STUDENT) && isConfirmed -> {
                        AuthUiState.StudentPanel(profile.copy(role = savedRole))
                    }
                    (savedRole == UserRole.FACULTY) && isConfirmed -> {
                        AuthUiState.FacultyPanel(profile.copy(role = savedRole))
                    }
                    (savedRole == UserRole.HOD) && isConfirmed -> {
                        AuthUiState.HodPanel(profile.copy(role = savedRole))
                    }
                    (savedRole != null) && isConfirmed -> {
                        AuthUiState.AuthenticatedPlaceholder(profile.copy(role = savedRole), savedRole)
                    }
                    savedRole != null -> {
                        AuthUiState.ProfileConfirmation(profile.copy(role = savedRole), savedRole)
                    }
                    else -> {
                        AuthUiState.RoleSelection(profile, null)
                    }
                }
            }.onFailure { exception ->
                val message = exception.localizedMessage ?: "Authentication failed or was cancelled."
                _uiState.value = AuthUiState.Unauthenticated(
                    isLoading = false,
                    errorMessage = message
                )
            }
        }
    }

    fun onActivityResumed() {
        // When returning from OAuth browser, do NOT hijack with old cached profile.
        // Wait for onNewIntent callback. If user cancelled browser, reset loading.
        val currentState = _uiState.value
        if (awaitingBrowserCallback && currentState is AuthUiState.Unauthenticated && currentState.isLoading) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(1500)
                if (awaitingBrowserCallback && _uiState.value is AuthUiState.Unauthenticated) {
                    awaitingBrowserCallback = false
                    _uiState.value = AuthUiState.Unauthenticated(isLoading = false)
                }
            }
        }
    }

    fun selectRole(role: UserRole) {
        val currentState = _uiState.value
        if (currentState is AuthUiState.RoleSelection) {
            _uiState.value = currentState.copy(selectedRole = role, errorMessage = null)
        }
    }

    fun continueFromRoleSelection() {
        val currentState = _uiState.value
        if (currentState is AuthUiState.RoleSelection) {
            val role = currentState.selectedRole
            if (role == null) {
                _uiState.value = currentState.copy(errorMessage = "Please select a role to continue.")
                return
            }

            authRepository.saveSelectedRole(role)
            val updatedProfile = currentState.user.copy(role = role)
            _uiState.value = AuthUiState.ProfileConfirmation(updatedProfile, role)
        }
    }

    fun resetCurrentRoleForDev() {
        val profile = authRepository.getCurrentUserProfile() ?: return
        authRepository.clearDevRoleData()
        _uiState.value = AuthUiState.RoleSelection(profile, null)
    }

    fun switchRoleDev(targetRole: UserRole) {
        val profile = authRepository.getCurrentUserProfile() ?: return
        authRepository.saveSelectedRole(targetRole)
        viewModelScope.launch {
            authRepository.confirmProfile()
            val updatedUser = profile.copy(role = targetRole, isProfileConfirmed = true)
            _uiState.value = when (targetRole) {
                UserRole.STUDENT -> AuthUiState.StudentPanel(updatedUser)
                UserRole.FACULTY -> AuthUiState.FacultyPanel(updatedUser)
                UserRole.HOD -> AuthUiState.HodPanel(updatedUser)
            }
        }
    }

    private fun canTransitionRole(existingRole: UserRole, newRole: UserRole): Boolean {
        return true
    }

    private fun getRoleConflictErrorMessage(existingRole: UserRole, newRole: UserRole): String {
        return when (existingRole) {
            UserRole.STUDENT -> "An account registered as Student cannot switch to Faculty or HOD."
            UserRole.HOD -> "An account registered as HOD cannot switch to other roles."
            UserRole.FACULTY -> "Faculty accounts cannot switch to Student or HOD."
        }
    }

    fun backToRoleSelection() {
        val currentState = _uiState.value
        if (currentState is AuthUiState.ProfileConfirmation) {
            _uiState.value = AuthUiState.RoleSelection(currentState.user, currentState.role)
        }
    }

    fun confirmProfile(department: String? = null) {
        val currentState = _uiState.value
        if (currentState is AuthUiState.ProfileConfirmation) {
            _uiState.value = currentState.copy(isSubmitting = true)
            viewModelScope.launch {
                authRepository.confirmProfile(department)
                val confirmedUser = currentState.user.copy(
                    isProfileConfirmed = true,
                    department = department ?: currentState.user.department
                )
                _uiState.value = when (currentState.role) {
                    UserRole.STUDENT -> AuthUiState.StudentPanel(confirmedUser)
                    UserRole.FACULTY -> AuthUiState.FacultyPanel(confirmedUser)
                    UserRole.HOD -> AuthUiState.HodPanel(confirmedUser)
                    else -> AuthUiState.AuthenticatedPlaceholder(
                        confirmedUser,
                        currentState.role
                    )
                }
            }
        }
    }

    fun updateDepartment(department: String) {
        viewModelScope.launch {
            authRepository.updateDepartment(department)
            val currentState = _uiState.value
            if (currentState is AuthUiState.StudentPanel) {
                _uiState.value = AuthUiState.StudentPanel(currentState.user.copy(department = department))
            } else if (currentState is AuthUiState.FacultyPanel) {
                _uiState.value = AuthUiState.FacultyPanel(currentState.user.copy(department = department))
            } else if (currentState is AuthUiState.HodPanel) {
                _uiState.value = AuthUiState.HodPanel(currentState.user.copy(department = department))
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _uiState.value = AuthUiState.Unauthenticated(isLoading = false, errorMessage = null)
        }
    }

    fun dismissError() {
        val currentState = _uiState.value
        if (currentState is AuthUiState.Unauthenticated) {
            _uiState.value = currentState.copy(errorMessage = null)
        } else if (currentState is AuthUiState.RoleSelection) {
            _uiState.value = currentState.copy(errorMessage = null)
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
                return AuthViewModel(AuthRepositoryImpl.getInstance(context)) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
