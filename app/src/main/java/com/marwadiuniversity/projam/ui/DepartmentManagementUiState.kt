package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.Department

data class DepartmentManagementUiState(
    val isLoading: Boolean = false,
    val departments: List<Department> = emptyList(),
    val filteredDepartments: List<Department> = emptyList(),
    val searchQuery: String = "",
    val isSubmitting: Boolean = false,
    val editingDepartment: Department? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
