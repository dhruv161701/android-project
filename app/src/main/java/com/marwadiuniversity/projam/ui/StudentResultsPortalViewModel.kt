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

class StudentResultsPortalViewModel(
    private val repository: ResultRepository,
    private val studentId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<StudentResultsPortalUiState>(StudentResultsPortalUiState.Loading)
    val uiState: StateFlow<StudentResultsPortalUiState> = _uiState.asStateFlow()

    init {
        loadPublishedResults()
        observeUpdates()
    }

    private fun observeUpdates() {
        repository.observeResultUpdates()
            .onEach {
                loadPublishedResults(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadPublishedResults(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is StudentResultsPortalUiState.Success) {
            _uiState.value = StudentResultsPortalUiState.Loading
        } else if (currentState is StudentResultsPortalUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true, errorMessage = null)
        }

        viewModelScope.launch {
            val result = repository.getStudentPublishedResults(studentId)
            if (result.isSuccess) {
                val list = result.getOrNull() ?: emptyList()
                if (list.isEmpty()) {
                    _uiState.value = StudentResultsPortalUiState.Empty()
                } else {
                    val currentDetail = (currentState as? StudentResultsPortalUiState.Success)?.selectedDetail
                    _uiState.value = StudentResultsPortalUiState.Success(
                        results = list,
                        selectedDetail = currentDetail,
                        isRefreshing = false
                    )
                }
            } else {
                if (currentState is StudentResultsPortalUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false)
                } else {
                    _uiState.value = StudentResultsPortalUiState.Error(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to load published results"
                    )
                }
            }
        }
    }

    fun loadResultDetail(snapshotId: String) {
        val currentState = _uiState.value as? StudentResultsPortalUiState.Success ?: return
        _uiState.value = currentState.copy(isLoadingDetail = true)

        viewModelScope.launch {
            val result = repository.getStudentPublishedResultDetail(snapshotId)
            val updatedState = _uiState.value as? StudentResultsPortalUiState.Success ?: return@launch
            if (result.isSuccess) {
                _uiState.value = updatedState.copy(
                    selectedDetail = result.getOrNull(),
                    isLoadingDetail = false
                )
            } else {
                _uiState.value = updatedState.copy(
                    isLoadingDetail = false,
                    errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to load result breakdown."
                )
            }
        }
    }

    fun dismissDetailDialog() {
        val currentState = _uiState.value as? StudentResultsPortalUiState.Success ?: return
        _uiState.value = currentState.copy(selectedDetail = null)
    }

    class Factory(
        private val context: Context,
        private val studentId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val repo = ResultRepositoryImpl(devRolePreferences = devPrefs)
            return StudentResultsPortalViewModel(repo, studentId) as T
        }
    }
}
