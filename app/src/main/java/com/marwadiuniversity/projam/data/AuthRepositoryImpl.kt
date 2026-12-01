package com.marwadiuniversity.projam.data

import android.content.Context
import android.content.Intent
import android.util.Base64
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.parseSessionFromFragment
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import io.github.jan.supabase.auth.SignOutScope

class AuthRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences,
) : AuthRepository {

    override val sessionStatus: Flow<SessionStatus>
        get() = client.auth.sessionStatus

    override suspend fun signInWithGoogle(): Result<Unit> {
        return try {
            try {
                client.auth.clearSession()
            } catch (_: Exception) {}
            client.auth.signInWith(
                provider = Google,
                redirectUrl = SupabaseConfig.REDIRECT_URI
            ) {
                queryParams["prompt"] = "select_account consent"
                queryParams["access_type"] = "offline"
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun handleAuthCallback(intent: Intent): Result<UserProfile> {
        val uri = intent.data ?: return Result.failure(IllegalArgumentException("No callback URI provided"))

        // Check if intent corresponds to projam://auth-callback
        val scheme = uri.scheme
        val host = uri.host
        if ((scheme != SupabaseConfig.AUTH_SCHEME) || (host != SupabaseConfig.AUTH_HOST)) {
            return Result.failure(IllegalArgumentException("Unrecognized callback URI: $uri"))
        }

        // Check query parameters for errors
        val error = uri.getQueryParameter("error")
        val errorDesc = uri.getQueryParameter("error_description")
        if (!error.isNullOrEmpty()) {
            return Result.failure(Exception(errorDesc ?: error))
        }

        // Check fragment for errors (used in implicit OAuth flow)
        val fragment = uri.fragment
        if (fragment != null && fragment.contains("error=")) {
            val errorDescription = fragment.substringAfter("error_description=", "")
                .substringBefore("&")
                .ifEmpty { fragment.substringAfter("error=", "").substringBefore("&") }
            return Result.failure(Exception(errorDescription.replace("+", " ")))
        }

        return try {
            val code = uri.getQueryParameter("code")
            if (!code.isNullOrEmpty()) {
                // PKCE flow code exchange
                val session = client.auth.exchangeCodeForSession(code)
                Result.success(mapToUserProfile(session.user))
            } else if (fragment != null && fragment.contains("access_token")) {
                // Implicit flow: parse session tokens from URL fragment
                val rawSession: UserSession = client.auth.parseSessionFromFragment(fragment)

                // Decode authenticated user identity directly from JWT access token payload
                val jwtPayload = decodeJwtPayload(rawSession.accessToken)
                val user = extractUserFromJwtPayload(jwtPayload)

                val completeSession = rawSession.copy(user = user)
                client.auth.importSession(completeSession, autoRefresh = false)

                Result.success(mapToUserProfile(user))
            } else {
                val user = client.auth.currentUserOrNull()
                if (user != null) {
                    Result.success(mapToUserProfile(user))
                } else {
                    Result.failure(Exception("Authentication callback did not contain session credentials."))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decodeJwtPayload(jwt: String): JsonObject? {
        return try {
            val parts = jwt.split(".")
            if (parts.size >= 2) {
                val payloadBase64 = parts[1]
                val decodedBytes = Base64.decode(
                    payloadBase64,
                    Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
                )
                val jsonString = String(decodedBytes, Charsets.UTF_8)
                Json.parseToJsonElement(jsonString).jsonObject
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractUserFromJwtPayload(payload: JsonObject?): UserInfo? {
        if (payload == null) return null
        val sub = payload["sub"]?.jsonPrimitive?.contentOrNull ?: return null
        val email = payload["email"]?.jsonPrimitive?.contentOrNull
        val userMetadata = payload["user_metadata"] as? JsonObject

        return UserInfo(
            id = sub,
            aud = "authenticated",
            email = email,
            userMetadata = userMetadata
        )
    }

    override suspend fun signOut(): Result<Unit> {
        try {
            client.auth.signOut(scope = SignOutScope.GLOBAL)
        } catch (_: Exception) {
            // Ignore network failures on signout
        } finally {
            try {
                client.auth.clearSession()
            } catch (_: Exception) {}
        }
        return Result.success(Unit)
    }

    override fun getCurrentUserProfile(): UserProfile? {
        val user = client.auth.currentUserOrNull() ?: return null
        return mapToUserProfile(user)
    }

    override suspend fun syncRemoteProfile(): Result<UserProfile?> {
        val user = client.auth.currentUserOrNull() ?: return Result.success(null)
        return try {
            val response = client.postgrest["profiles"].select {
                filter { eq("id", user.id) }
            }
            val body = response.data
            if (body.isNotBlank() && body != "null" && body != "[]") {
                val array = Json.parseToJsonElement(body).jsonArray
                if (array.isNotEmpty()) {
                    val obj = array[0].jsonObject
                    val roleStr = obj["role"]?.jsonPrimitive?.contentOrNull
                    val deptStr = obj["department"]?.jsonPrimitive?.contentOrNull
                    val isConfirmed = obj["is_confirmed"]?.jsonPrimitive?.booleanOrNull ?: (roleStr != null && roleStr != "student")

                    if (!roleStr.isNullOrBlank()) {
                        val roleEnum = when (roleStr.lowercase()) {
                            "hod" -> UserRole.HOD
                            "faculty", "guide_faculty" -> UserRole.FACULTY
                            "student" -> UserRole.STUDENT
                            else -> null
                        }
                        if (roleEnum != null) {
                            devRolePreferences.saveRole(user.id, roleEnum)
                        }
                    }
                    if (!deptStr.isNullOrBlank()) {
                        devRolePreferences.saveDepartment(user.id, deptStr)
                    }
                    if (isConfirmed) {
                        devRolePreferences.setProfileConfirmed(user.id, true)
                    }
                }
            } else {
                // Profile row is missing from public.profiles (e.g. database was truncated)
                val userName = user.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull
                    ?: user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: user.email?.substringBefore("@") ?: "Student"
                val avatarUrl = user.userMetadata?.get("avatar_url")?.jsonPrimitive?.contentOrNull
                    ?: user.userMetadata?.get("picture")?.jsonPrimitive?.contentOrNull
                val currentRole = devRolePreferences.getRole(user.id)
                val roleStr = when (currentRole) {
                    UserRole.HOD -> "hod"
                    UserRole.FACULTY -> "faculty"
                    else -> "student"
                }
                val dept = devRolePreferences.getDepartment(user.id) ?: "Computer Engineering"
                try {
                    client.postgrest["profiles"].upsert(buildJsonObject {
                        put("id", user.id)
                        put("email", user.email)
                        put("full_name", userName)
                        avatarUrl?.let { put("avatar_url", it) }
                        put("role", roleStr)
                        put("department", dept)
                        put("is_confirmed", devRolePreferences.isProfileConfirmed(user.id))
                    })
                } catch (e: Exception) {
                    android.util.Log.e("AuthRepository", "Failed self-healing profile upsert: ${e.message}")
                }
            }
            Result.success(getCurrentUserProfile())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun saveSelectedRole(role: UserRole) {
        val user = client.auth.currentUserOrNull() ?: return
        devRolePreferences.saveRole(user.id, role)
    }

    override fun getSelectedRole(userId: String?): UserRole? {
        val targetId = userId ?: client.auth.currentUserOrNull()?.id ?: return null
        return devRolePreferences.getRole(targetId)
    }

    override fun isProfileConfirmed(userId: String?): Boolean {
        val targetId = userId ?: client.auth.currentUserOrNull()?.id ?: return false
        return devRolePreferences.isProfileConfirmed(targetId)
    }

    override suspend fun confirmProfile(department: String?): Result<Unit> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("No authenticated user"))
        devRolePreferences.setProfileConfirmed(user.id, true)
        val chosenDept = department?.trim()?.ifEmpty { null } ?: devRolePreferences.getDepartment(user.id)
        devRolePreferences.saveDepartment(user.id, chosenDept)
        val role = devRolePreferences.getRole(user.id)
        if (role != null) {
            val roleStr = when (role) {
                UserRole.STUDENT -> "student"
                UserRole.FACULTY -> "faculty"
                UserRole.HOD -> "hod"
            }
            try {
                client.postgrest.rpc("set_my_role", buildJsonObject {
                    put("p_role", roleStr)
                    put("p_department", chosenDept)
                    put("p_user_id", user.id)
                })
            } catch (e: Exception) {
                android.util.Log.e("AuthRepository", "Failed calling set_my_role RPC: ${e.message}")
            }

            // Guaranteed direct upsert on profiles
            try {
                val userName = user.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull
                    ?: user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: user.email?.substringBefore("@") ?: "Student"
                val avatarUrl = user.userMetadata?.get("avatar_url")?.jsonPrimitive?.contentOrNull
                    ?: user.userMetadata?.get("picture")?.jsonPrimitive?.contentOrNull
                client.postgrest["profiles"].upsert(buildJsonObject {
                    put("id", user.id)
                    put("email", user.email)
                    put("full_name", userName)
                    avatarUrl?.let { put("avatar_url", it) }
                    put("role", roleStr)
                    put("department", chosenDept)
                    put("is_confirmed", true)
                })
            } catch (e: Exception) {
                android.util.Log.e("AuthRepository", "Direct profiles upsert failed: ${e.message}")
            }

            if (role == UserRole.FACULTY || role == UserRole.HOD) {
                try {
                    client.postgrest["faculty_profiles"].upsert(buildJsonObject {
                        put("id", user.id)
                        put("department", chosenDept)
                        put("designation", if (role == UserRole.HOD) "Head of Department" else "Assistant Professor")
                        put("cabin_location", "Staff Room 302")
                        put("max_teams", 3)
                        put("is_eligible", true)
                    })
                } catch (e: Exception) {
                    android.util.Log.e("AuthRepository", "Direct faculty_profiles upsert failed: ${e.message}")
                }
            }
        }
        return Result.success(Unit)
    }

    override suspend fun updateDepartment(department: String): Result<Unit> {
        val user = client.auth.currentUserOrNull() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val chosenDept = department.trim()
        devRolePreferences.saveDepartment(user.id, chosenDept)

        try {
            client.postgrest["profiles"].update(buildJsonObject {
                put("department", chosenDept)
            }) {
                filter { eq("id", user.id) }
            }
        } catch (e: Exception) {
            android.util.Log.e("AuthRepository", "Failed to update profile department in DB: ${e.message}")
        }
        return Result.success(Unit)
    }

    override fun clearDevRoleData() {
        val user = client.auth.currentUserOrNull() ?: return
        devRolePreferences.clear(user.id)
    }

    private fun mapToUserProfile(user: UserInfo?): UserProfile {
        if (user == null) {
            return UserProfile(
                id = "",
                name = "Google User",
                email = "",
                avatarUrl = null
            )
        }

        val metadata = user.userMetadata
        val fullName = metadata?.get("full_name")?.jsonPrimitive?.contentOrNull
            ?: metadata?.get("name")?.jsonPrimitive?.contentOrNull
            ?: metadata?.get("preferred_username")?.jsonPrimitive?.contentOrNull
            ?: user.email?.substringBefore("@")
            ?: "Google User"

        val avatar = metadata?.get("avatar_url")?.jsonPrimitive?.contentOrNull
            ?: metadata?.get("picture")?.jsonPrimitive?.contentOrNull

        val savedRole = devRolePreferences.getRole(user.id)
        val isConfirmed = devRolePreferences.isProfileConfirmed(user.id)
        val savedDept = devRolePreferences.getDepartment(user.id)

        return UserProfile(
            id = user.id,
            name = fullName,
            email = user.email ?: "",
            avatarUrl = avatar,
            role = savedRole,
            isProfileConfirmed = isConfirmed,
            department = savedDept
        )
    }

    companion object {
        @Volatile
        private var instance: AuthRepositoryImpl? = null

        fun getInstance(context: Context): AuthRepositoryImpl {
            return instance ?: synchronized(this) {
                instance ?: AuthRepositoryImpl(
                    devRolePreferences = DevRolePreferences.getInstance(context)
                ).also { instance = it }
            }
        }
    }
}
