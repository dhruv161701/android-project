package com.marwadiuniversity.projam.data

import android.content.Intent
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val sessionStatus: Flow<SessionStatus>

    suspend fun signInWithGoogle(): Result<Unit>
    suspend fun handleAuthCallback(intent: Intent): Result<UserProfile>
    suspend fun signOut(): Result<Unit>

    fun getCurrentUserProfile(): UserProfile?
    suspend fun syncRemoteProfile(): Result<UserProfile?>
    fun saveSelectedRole(role: UserRole)
    fun getSelectedRole(userId: String? = null): UserRole?
    fun isProfileConfirmed(userId: String? = null): Boolean
    suspend fun confirmProfile(department: String? = null): Result<Unit>
    suspend fun updateDepartment(department: String): Result<Unit>
    fun clearDevRoleData()
}
