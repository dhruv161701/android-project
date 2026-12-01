package com.marwadiuniversity.projam.model

data class UserProfile(
    val id: String,
    val name: String,
    val email: String,
    val avatarUrl: String?,
    val role: UserRole? = null,
    val isProfileConfirmed: Boolean = false,
    val department: String? = "Computer Engineering"
)
