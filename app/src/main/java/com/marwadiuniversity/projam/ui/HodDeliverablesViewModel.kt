package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DeliverableRepository
import com.marwadiuniversity.projam.data.DeliverableRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.ProjectDeliverable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HodDeliverablesViewModel(
    private val repository: DeliverableRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HodDeliverablesUiState())
    val uiState: StateFlow<HodDeliverablesUiState> = _uiState.asStateFlow()

    init {
        loadDeliverables()
    }

    fun loadDeliverables(
        statusFilter: String? = _uiState.value.selectedStatusFilter,
        query: String? = _uiState.value.searchQuery,
        silent: Boolean = false
    ) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val result = repository.getHodDeliverables(statusFilter, query)

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    deliverables = result.getOrDefault(current.deliverables),
                    errorMessage = if (result.isFailure && !silent) {
                        result.exceptionOrNull()?.message ?: "Failed to load deliverables"
                    } else null
                )
            }
        }
    }

    fun setStatusFilter(status: String?) {
        _uiState.update { it.copy(selectedStatusFilter = status) }
        loadDeliverables(statusFilter = status, silent = true)
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadDeliverables(query = query, silent = true)
    }

    fun selectDeliverable(deliverable: ProjectDeliverable) {
        _uiState.update { it.copy(selectedDeliverable = deliverable) }
    }

    fun dismissDeliverable() {
        _uiState.update { it.copy(selectedDeliverable = null) }
    }

    fun saveDeliverable(
        id: String?,
        title: String,
        description: String?,
        instructions: String?,
        dueDate: String,
        requiredCategory: String,
        allowedFormats: List<String>,
        maxFileSizeMb: Int,
        isRequired: Boolean,
        allowLate: Boolean,
        status: String = "published",
        departmentId: String? = null,
        periodId: String? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, errorMessage = null) }
            val result = repository.upsertDeliverable(
                id = id,
                title = title,
                description = description,
                instructions = instructions,
                dueDate = dueDate,
                requiredCategory = requiredCategory,
                allowedFormats = allowedFormats,
                maxFileSizeMb = maxFileSizeMb,
                isRequired = isRequired,
                allowLate = allowLate,
                status = status,
                departmentId = departmentId,
                periodId = periodId
            )
            _uiState.update { current ->
                if (result.isSuccess) {
                    val saved = result.getOrThrow()
                    val list = current.deliverables.toMutableList()
                    list.removeAll { it.id == saved.id }
                    list.add(0, saved)
                    current.copy(
                        isActionLoading = false,
                        deliverables = list,
                        selectedDeliverable = null,
                        actionSuccessMessage = if (id == null) "Deliverable created successfully!" else "Deliverable updated successfully!"
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to save deliverable"
                    )
                }
            }
        }
    }

    fun publishDeliverable(id: String) {
        val deliv = _uiState.value.deliverables.firstOrNull { it.id == id } ?: return
        saveDeliverable(
            id = deliv.id,
            title = deliv.title,
            description = deliv.description,
            instructions = deliv.submissionInstructions,
            dueDate = deliv.dueDate,
            requiredCategory = deliv.requiredCategory,
            allowedFormats = deliv.allowedFormats,
            maxFileSizeMb = deliv.maxFileSizeMb,
            isRequired = deliv.isRequired,
            allowLate = deliv.allowLateSubmissions,
            status = "published",
            departmentId = deliv.departmentId,
            periodId = deliv.academicPeriodId
        )
    }

    fun archiveDeliverable(id: String) {
        val deliv = _uiState.value.deliverables.firstOrNull { it.id == id } ?: return
        saveDeliverable(
            id = deliv.id,
            title = deliv.title,
            description = deliv.description,
            instructions = deliv.submissionInstructions,
            dueDate = deliv.dueDate,
            requiredCategory = deliv.requiredCategory,
            allowedFormats = deliv.allowedFormats,
            maxFileSizeMb = deliv.maxFileSizeMb,
            isRequired = deliv.isRequired,
            allowLate = deliv.allowLateSubmissions,
            status = "archived",
            departmentId = deliv.departmentId,
            periodId = deliv.academicPeriodId
        )
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HodDeliverablesViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = DeliverableRepositoryImpl(devRolePreferences = prefs)
                return HodDeliverablesViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
