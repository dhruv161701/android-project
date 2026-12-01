package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.HodRepositoryImpl
import com.marwadiuniversity.projam.model.AcademicPeriod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AcademicPeriodViewModel(
    private val hodRepository: HodRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AcademicPeriodUiState(isLoading = true))
    val uiState: StateFlow<AcademicPeriodUiState> = _uiState.asStateFlow()

    init {
        loadAcademicPeriods()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            hodRepository.observeHodRealtime().collectLatest {
                loadAcademicPeriods(silent = true)
            }
        }
    }

    fun loadAcademicPeriods(silent: Boolean = false) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }
        viewModelScope.launch {
            val result = hodRepository.getAcademicPeriods()
            result.onSuccess { list ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    periods = list,
                    errorMessage = null
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = ex.localizedMessage ?: "Failed to load academic periods."
                )
            }
        }
    }

    fun openCreateDialog() {
        _uiState.value = _uiState.value.copy(editingPeriod = null, errorMessage = null)
    }

    fun openEditDialog(period: AcademicPeriod) {
        _uiState.value = _uiState.value.copy(editingPeriod = period, errorMessage = null)
    }

    fun saveAcademicPeriod(
        name: String,
        code: String,
        startDate: String,
        endDate: String,
        isActive: Boolean
    ) {
        val trimmedName = name.trim()
        val trimmedCode = code.trim().uppercase()

        if (trimmedName.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Academic period name is required.")
            return
        }
        if (trimmedCode.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Academic period code is required.")
            return
        }
        if (startDate.isBlank() || endDate.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Start date and end date are required.")
            return
        }
        if (endDate < startDate) {
            _uiState.value = _uiState.value.copy(errorMessage = "End date must be on or after start date.")
            return
        }
        if (_uiState.value.isSubmitting) return

        _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null)

        viewModelScope.launch {
            val editingId = _uiState.value.editingPeriod?.id
            val result = hodRepository.upsertAcademicPeriod(
                id = editingId,
                name = trimmedName,
                code = trimmedCode,
                startDate = startDate,
                endDate = endDate,
                isActive = isActive
            )
            result.onSuccess { savedPeriod ->
                val current = _uiState.value.periods.toMutableList()
                val idx = current.indexOfFirst { it.id == savedPeriod.id }
                if (idx != -1) {
                    current[idx] = savedPeriod
                } else {
                    current.add(0, savedPeriod)
                }

                // If marked active, ensure only this period is active
                val updatedList = if (savedPeriod.isActive) {
                    current.map { if (it.id == savedPeriod.id) it else it.copy(isActive = false) }
                } else {
                    current
                }

                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    periods = updatedList,
                    editingPeriod = null,
                    actionSuccessMessage = if (editingId != null) "Academic period updated." else "Academic period created."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = ex.localizedMessage ?: "Failed to save academic period."
                )
            }
        }
    }

    fun activatePeriod(period: AcademicPeriod) {
        if (period.isActive) return
        viewModelScope.launch {
            val result = hodRepository.upsertAcademicPeriod(
                id = period.id,
                name = period.name,
                code = period.code,
                startDate = period.startDate,
                endDate = period.endDate,
                isActive = true
            )
            result.onSuccess { updated ->
                val updatedList = _uiState.value.periods.map {
                    if (it.id == updated.id) updated else it.copy(isActive = false)
                }
                _uiState.value = _uiState.value.copy(
                    periods = updatedList,
                    actionSuccessMessage = "'${updated.name}' set as active academic period."
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    errorMessage = ex.localizedMessage ?: "Failed to activate academic period."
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
            return AcademicPeriodViewModel(hodRepo) as T
        }
    }
}
