package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.ResultRepository
import com.marwadiuniversity.projam.data.ResultRepositoryImpl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class StudentResultVerificationViewModel(
    private val repository: ResultRepository,
    private val roundId: String,
    private val roundName: String = ""
) : ViewModel() {

    private val _uiState = MutableStateFlow<StudentResultVerificationUiState>(StudentResultVerificationUiState.Loading)
    val uiState: StateFlow<StudentResultVerificationUiState> = _uiState.asStateFlow()

    init {
        loadStudents()
        observeUpdates()
    }

    private fun observeUpdates() {
        repository.observeResultUpdates()
            .onEach {
                loadStudents(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadStudents(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is StudentResultVerificationUiState.Success) {
            _uiState.value = StudentResultVerificationUiState.Loading
        } else if (currentState is StudentResultVerificationUiState.Success) {
            _uiState.value = currentState.copy(
                isRefreshing = true,
                actionSuccessMessage = if (silent) currentState.actionSuccessMessage else null,
                actionErrorMessage = if (silent) currentState.actionErrorMessage else null
            )
        }

        viewModelScope.launch {
            val result = repository.getRoundStudentResultsForVerification(roundId)
            if (result.isSuccess) {
                val list = result.getOrNull() ?: emptyList()
                val latestState = _uiState.value as? StudentResultVerificationUiState.Success
                val currentSearch = latestState?.searchQuery ?: ""
                val currentDiscrepancyOnly = latestState?.filterDiscrepanciesOnly ?: false
                val selectedDetail = latestState?.selectedStudentDetail
                val successMsg = if (silent) latestState?.actionSuccessMessage else null
                val errorMsg = if (silent) latestState?.actionErrorMessage else null

                _uiState.value = StudentResultVerificationUiState.Success(
                    roundId = roundId,
                    roundName = roundName,
                    students = list,
                    selectedStudentDetail = selectedDetail,
                    searchQuery = currentSearch,
                    filterDiscrepanciesOnly = currentDiscrepancyOnly,
                    isRefreshing = false,
                    actionSuccessMessage = successMsg,
                    actionErrorMessage = errorMsg
                )
            } else {
                if (currentState is StudentResultVerificationUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false)
                } else {
                    _uiState.value = StudentResultVerificationUiState.Error(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to load student verification results"
                    )
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        val currentState = _uiState.value as? StudentResultVerificationUiState.Success ?: return
        _uiState.value = currentState.copy(searchQuery = query)
    }

    fun toggleDiscrepanciesOnly(filterOnly: Boolean) {
        val currentState = _uiState.value as? StudentResultVerificationUiState.Success ?: return
        _uiState.value = currentState.copy(filterDiscrepanciesOnly = filterOnly)
    }

    fun loadStudentDetail(studentId: String) {
        val currentState = _uiState.value as? StudentResultVerificationUiState.Success ?: return
        _uiState.value = currentState.copy(isLoadingDetail = true)

        viewModelScope.launch {
            val result = repository.getStudentResultVerificationDetail(roundId, studentId)
            val updatedState = _uiState.value as? StudentResultVerificationUiState.Success ?: return@launch
            if (result.isSuccess) {
                _uiState.value = updatedState.copy(
                    selectedStudentDetail = result.getOrNull(),
                    isLoadingDetail = false
                )
            } else {
                _uiState.value = updatedState.copy(
                    isLoadingDetail = false,
                    actionErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to load detailed verification breakdown."
                )
            }
        }
    }

    fun dismissDetailDialog() {
        val currentState = _uiState.value as? StudentResultVerificationUiState.Success ?: return
        _uiState.value = currentState.copy(selectedStudentDetail = null)
    }

    fun finalizeResults(hodId: String? = null) {
        val currentState = _uiState.value as? StudentResultVerificationUiState.Success ?: return
        viewModelScope.launch {
            val result = repository.finalizeReviewRoundResults(roundId, hodId)
            if (result.isSuccess) {
                val studentsResult = repository.getRoundStudentResultsForVerification(roundId)
                val list = studentsResult.getOrNull() ?: currentState.students
                _uiState.value = currentState.copy(
                    students = list,
                    isRefreshing = false,
                    actionSuccessMessage = "Results finalized and frozen successfully.",
                    actionErrorMessage = null
                )
            } else {
                _uiState.value = currentState.copy(
                    actionErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to finalize results."
                )
            }
        }
    }

    fun publishResults(hodId: String? = null) {
        val currentState = _uiState.value as? StudentResultVerificationUiState.Success ?: return
        viewModelScope.launch {
            val result = repository.publishReviewRoundResults(roundId, hodId)
            if (result.isSuccess) {
                val studentsResult = repository.getRoundStudentResultsForVerification(roundId)
                val list = studentsResult.getOrNull() ?: currentState.students
                _uiState.value = currentState.copy(
                    students = list,
                    isRefreshing = false,
                    actionSuccessMessage = "Results published to students successfully.",
                    actionErrorMessage = null
                )
            } else {
                _uiState.value = currentState.copy(
                    actionErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to publish results."
                )
            }
        }
    }

    fun clearMessages() {
        val currentState = _uiState.value as? StudentResultVerificationUiState.Success ?: return
        _uiState.value = currentState.copy(actionSuccessMessage = null, actionErrorMessage = null)
    }

    class Factory(
        private val context: Context,
        private val roundId: String,
        private val roundName: String = ""
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val repo = ResultRepositoryImpl(devRolePreferences = devPrefs)
            return StudentResultVerificationViewModel(repo, roundId, roundName) as T
        }
    }
}
