package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole

sealed interface AuthUiState {
    /**
     * Cold startup state while inspecting cached session.
     */
    data object Initializing : AuthUiState

    /**
     * Page 1: Welcome & Google Sign-In screen.
     */
    data class Unauthenticated(
        val isLoading: Boolean = false,
        val errorMessage: String? = null
    ) : AuthUiState

    /**
     * Page 2: Temporary Role Selection screen.
     */
    data class RoleSelection(
        val user: UserProfile,
        val selectedRole: UserRole? = null,
        val errorMessage: String? = null
    ) : AuthUiState

    /**
     * Page 3: Complete Your Profile confirmation screen.
     */
    data class ProfileConfirmation(
        val user: UserProfile,
        val role: UserRole,
        val isSubmitting: Boolean = false,
        val errorMessage: String? = null
    ) : AuthUiState

    /**
     * Role Placeholder screen for Guide, Review Panel, and HOD roles.
     */
    data class AuthenticatedPlaceholder(
        val user: UserProfile,
        val role: UserRole
    ) : AuthUiState

    /**
     * Batch 2: Student Panel root navigation state.
     */
    data class StudentPanel(
        val user: UserProfile
    ) : AuthUiState

    /**
     * Batch 6: Faculty Panel root navigation state.
     */
    data class FacultyPanel(
        val user: UserProfile
    ) : AuthUiState

    /**
     * Batch 8: HOD Panel root navigation state.
     */
    data class HodPanel(
        val user: UserProfile
    ) : AuthUiState

    /**
     * Batch 10: Review Panel Faculty root navigation state.
     */
    data class ReviewPanelFaculty(
        val user: UserProfile
    ) : AuthUiState
}
