package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.UserDirectoryItem

data class UserDirectoryUiState(
    val isLoading: Boolean = false,
    val users: List<UserDirectoryItem> = emptyList(),
    val filteredUsers: List<UserDirectoryItem> = emptyList(),
    val searchQuery: String = "",
    val roleFilter: String = "All",
    val departmentFilter: String = "All",
    val errorMessage: String? = null
)
