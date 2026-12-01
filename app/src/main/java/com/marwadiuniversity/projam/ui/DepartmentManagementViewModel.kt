package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.HodRepositoryImpl
import com.marwadiuniversity.projam.model.Department
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DepartmentManagementViewModel(
    private val hodRepository: HodRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DepartmentManagementUiState(isLoading = true))
    val uiState: StateFlow<DepartmentManagementUiState> = _uiState.asStateFlow()

    init {
        loadDepartments()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            hodRepository.observeHodRealtime().collectLatest {
                loadDepartments(silent = true)
            }
        }
    }

    fun loadDepartments(silent: Boolean = false) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }
        viewModelScope.launch {
            val result = hodRepository.getDepartments()
            result.onSuccess { list ->
                val filtered = applyFilter(list, _uiState.value.searchQuery)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    departments = list,
                    filteredDepartments = filtered,
                    errorMessage = null
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = ex.localizedMessage ?: "Failed to load departments."
                )
            }
        }
    }

    fun searchDepartments(query: String) {
        _uiState.value = _uiState.value.copy(
            searchQuery = query,
            filteredDepartments = applyFilter(_uiState.value.departments, query)
        )
    }

    private fun applyFilter(list: List<Department>, query: String): List<Department> {
        if (query.isBlank()) return list
        val q = query.trim()
        return list.filter {
            it.name.contains(q, ignoreCase = true) || it.code.contains(q, ignoreCase = true)
        }
    }

    fun openCreateDialog() {
        _uiState.value = _uiState.value.copy(editingDepartment = null, errorMessage = null)
    }

    fun openEditDialog(department: Department) {
        _uiState.value = _uiState.value.copy(editingDepartment = department, errorMessage = null)
    }

    fun saveDepartment(
        code: String,
        name: String,
        description: String?,
        isActive: Boolean
    ) {
        val trimmedCode = code.trim().uppercase()
        val trimmedName = name.trim()

        if (trimmedCode.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Department code is required.")
            return
        }
        if (trimmedName.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Department name is required.")
            return
        }
        if (_uiState.value.isSubmitting) return

        _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null)

        viewModelScope.launch {
            val editingId = _uiState.value.editingDepartment?.id
            val result = hodRepository.upsertDepartment(
                id = editingId,
                code = trimmedCode,
                name = trimmedName,
                description = description?.trim(),
                isActive = isActive
            )
            result.onSuccess { savedDept ->
                val current = _uiState.value.departments.toMutableList()
                val idx = current.indexOfFirst { it.id == savedDept.id }
                if (idx != -1) {
                    current[idx] = savedDept
                } else {
                    current.add(0, savedDept)
                }
                val filtered = applyFilter(current, _uiState.value.searchQuery)
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    departments = current,
                    filteredDepartments = filtered,
                    editingDepartment = null,
                    actionSuccessMessage = if (editingId != null) "Department updated successfully." else "Department created successfully."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = ex.localizedMessage ?: "Failed to save department."
                )
            }
        }
    }

    fun toggleDepartmentActive(department: Department) {
        val newStatus = !department.isActive
        viewModelScope.launch {
            val result = hodRepository.upsertDepartment(
                id = department.id,
                code = department.code,
                name = department.name,
                description = department.description,
                isActive = newStatus
            )
            result.onSuccess { updated ->
                val current = _uiState.value.departments.map {
                    if (it.id == updated.id) updated else it
                }
                _uiState.value = _uiState.value.copy(
                    departments = current,
                    filteredDepartments = applyFilter(current, _uiState.value.searchQuery),
                    actionSuccessMessage = if (newStatus) "Department activated." else "Department deactivated."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    errorMessage = ex.localizedMessage ?: "Failed to update department status."
                )
            }
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(actionSuccessMessage = null, errorMessage = null)
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val hodRepo = HodRepositoryImpl.getInstance(context)
            return DepartmentManagementViewModel(hodRepo) as T
        }
    }
}
