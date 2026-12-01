package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.HodRepositoryImpl
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FacultyDirectoryViewModel(
    private val hodRepository: HodRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FacultyDirectoryUiState(isLoading = true))
    val uiState: StateFlow<FacultyDirectoryUiState> = _uiState.asStateFlow()

    init {
        loadFaculty()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            hodRepository.observeHodRealtime().collectLatest {
                loadFaculty(silent = true)
            }
        }
    }

    fun loadFaculty(silent: Boolean = false) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }
        viewModelScope.launch {
            val result = hodRepository.getFacultyDirectory()
            result.onSuccess { list ->
                val filtered = applyFilters(list, _uiState.value.searchQuery, _uiState.value.departmentFilter)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    facultyList = list,
                    filteredFaculty = filtered,
                    errorMessage = null
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = ex.localizedMessage ?: "Failed to load faculty directory."
                )
            }
        }
    }

    fun searchFaculty(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        val filtered = applyFilters(_uiState.value.facultyList, query, _uiState.value.departmentFilter)
        _uiState.value = _uiState.value.copy(filteredFaculty = filtered)
    }

    fun filterByDepartment(dept: String) {
        _uiState.value = _uiState.value.copy(departmentFilter = dept)
        val filtered = applyFilters(_uiState.value.facultyList, _uiState.value.searchQuery, dept)
        _uiState.value = _uiState.value.copy(filteredFaculty = filtered)
    }

    private fun applyFilters(
        list: List<HodFacultyGuideDistribution>,
        query: String,
        dept: String
    ): List<HodFacultyGuideDistribution> {
        var res = list
        if (query.isNotBlank()) {
            val q = query.trim()
            res = res.filter {
                it.facultyName.contains(q, ignoreCase = true) ||
                        it.department.contains(q, ignoreCase = true) ||
                        it.designation.contains(q, ignoreCase = true)
            }
        }
        if (dept.isNotBlank() && dept != "All") {
            res = res.filter { it.department.equals(dept, ignoreCase = true) }
        }
        return res
    }

    fun openCapacityDialog(faculty: HodFacultyGuideDistribution) {
        _uiState.value = _uiState.value.copy(selectedFacultyForEdit = faculty, errorMessage = null)
    }

    fun closeCapacityDialog() {
        _uiState.value = _uiState.value.copy(selectedFacultyForEdit = null)
    }

    fun updateGuideCapacity(
        maxTeams: Int,
        isEligible: Boolean,
        designation: String?,
        department: String?
    ) {
        val faculty = _uiState.value.selectedFacultyForEdit ?: return
        if (maxTeams < 1) {
            _uiState.value = _uiState.value.copy(errorMessage = "Maximum teams must be at least 1.")
            return
        }
        if (_uiState.value.isUpdating) return

        _uiState.value = _uiState.value.copy(isUpdating = true, errorMessage = null)

        viewModelScope.launch {
            val result = hodRepository.updateFacultyGuideCapacity(
                facultyId = faculty.facultyId,
                maxTeams = maxTeams,
                isEligible = isEligible,
                designation = designation,
                department = department
            )
            result.onSuccess { updated ->
                val current = _uiState.value.facultyList.map {
                    if (it.facultyId == updated.facultyId) updated else it
                }
                val filtered = applyFilters(current, _uiState.value.searchQuery, _uiState.value.departmentFilter)
                val overCapacityNotice = if (updated.isOverCapacity) {
                    " Note: ${updated.facultyName} currently has ${updated.assignedTeamsCount} teams (over the new limit of $maxTeams)."
                } else ""

                _uiState.value = _uiState.value.copy(
                    isUpdating = false,
                    facultyList = current,
                    filteredFaculty = filtered,
                    selectedFacultyForEdit = null,
                    actionSuccessMessage = "Guide capacity updated for ${updated.facultyName}.$overCapacityNotice"
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isUpdating = false,
                    errorMessage = ex.localizedMessage ?: "Failed to update guide capacity."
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
            return FacultyDirectoryViewModel(hodRepo) as T
        }
    }
}
