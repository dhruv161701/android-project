package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.HodRepositoryImpl
import com.marwadiuniversity.projam.model.UserDirectoryItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class UserDirectoryViewModel(
    private val hodRepository: HodRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(UserDirectoryUiState(isLoading = true))
    val uiState: StateFlow<UserDirectoryUiState> = _uiState.asStateFlow()

    init {
        loadUsers()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            hodRepository.observeHodRealtime().collectLatest {
                loadUsers(silent = true)
            }
        }
    }

    fun loadUsers(silent: Boolean = false) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }
        viewModelScope.launch {
            val result = hodRepository.getUserDirectory()
            result.onSuccess { list ->
                val filtered = applyFilters(
                    list,
                    _uiState.value.searchQuery,
                    _uiState.value.roleFilter,
                    _uiState.value.departmentFilter
                )
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    users = list,
                    filteredUsers = filtered,
                    errorMessage = null
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = ex.localizedMessage ?: "Failed to load user directory."
                )
            }
        }
    }

    fun searchUsers(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        val filtered = applyFilters(
            _uiState.value.users,
            query,
            _uiState.value.roleFilter,
            _uiState.value.departmentFilter
        )
        _uiState.value = _uiState.value.copy(filteredUsers = filtered)
    }

    fun filterByRole(role: String) {
        _uiState.value = _uiState.value.copy(roleFilter = role)
        val filtered = applyFilters(
            _uiState.value.users,
            _uiState.value.searchQuery,
            role,
            _uiState.value.departmentFilter
        )
        _uiState.value = _uiState.value.copy(filteredUsers = filtered)
    }

    fun filterByDepartment(dept: String) {
        _uiState.value = _uiState.value.copy(departmentFilter = dept)
        val filtered = applyFilters(
            _uiState.value.users,
            _uiState.value.searchQuery,
            _uiState.value.roleFilter,
            dept
        )
        _uiState.value = _uiState.value.copy(filteredUsers = filtered)
    }

    private fun applyFilters(
        list: List<UserDirectoryItem>,
        query: String,
        role: String,
        dept: String
    ): List<UserDirectoryItem> {
        var res = list
        if (query.isNotBlank()) {
            val q = query.trim()
            res = res.filter {
                it.name.contains(q, ignoreCase = true) ||
                        it.email.contains(q, ignoreCase = true) ||
                        (it.activeTeamName?.contains(q, ignoreCase = true) == true)
            }
        }
        if (role.isNotBlank() && role != "All") {
            val roleLower = role.lowercase()
            res = res.filter { user ->
                when (roleLower) {
                    "students", "student" -> user.role.equals("student", ignoreCase = true)
                    "faculty", "guide_faculty", "faculty guide" -> {
                        user.role.equals("faculty", ignoreCase = true) ||
                                user.role.equals("guide_faculty", ignoreCase = true) ||
                                user.role.equals("review_panel", ignoreCase = true)
                    }
                    "hod", "head of department" -> user.role.equals("hod", ignoreCase = true)
                    else -> user.role.equals(role, ignoreCase = true)
                }
            }
        }
        if (dept.isNotBlank() && dept != "All") {
            res = res.filter { it.department.equals(dept, ignoreCase = true) }
        }
        return res
    }

    fun updateUserRoleAndDepartment(
        userId: String,
        role: String,
        department: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            val result = hodRepository.updateUserRoleAndDepartment(userId, role, department)
            result.onSuccess {
                loadUsers(silent = true)
                onComplete(true, null)
            }.onFailure { ex ->
                onComplete(false, ex.localizedMessage ?: "Failed to update user")
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val hodRepo = HodRepositoryImpl.getInstance(context)
            return UserDirectoryViewModel(hodRepo) as T
        }
    }
}
