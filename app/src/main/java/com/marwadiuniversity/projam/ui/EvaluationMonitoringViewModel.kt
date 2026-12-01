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

class EvaluationMonitoringViewModel(
    private val repository: ResultRepository,
    private val roundId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow<EvaluationMonitoringUiState>(EvaluationMonitoringUiState.Loading)
    val uiState: StateFlow<EvaluationMonitoringUiState> = _uiState.asStateFlow()

    init {
        loadMonitoring()
        observeUpdates()
    }

    private fun observeUpdates() {
        repository.observeResultUpdates()
            .onEach {
                loadMonitoring(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadMonitoring(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is EvaluationMonitoringUiState.Success) {
            _uiState.value = EvaluationMonitoringUiState.Loading
        } else if (currentState is EvaluationMonitoringUiState.Success) {
            _uiState.value = currentState.copy(
                isRefreshing = true,
                actionSuccessMessage = if (silent) currentState.actionSuccessMessage else null,
                actionErrorMessage = if (silent) currentState.actionErrorMessage else null
            )
        }

        viewModelScope.launch {
            val result = repository.getRoundEvaluationMonitoring(roundId)
            if (result.isSuccess) {
                val data = result.getOrNull()!!
                val latestState = _uiState.value as? EvaluationMonitoringUiState.Success
                val currentTab = latestState?.selectedTab ?: 0
                val successMsg = if (silent) latestState?.actionSuccessMessage else null
                val errorMsg = if (silent) latestState?.actionErrorMessage else null
                _uiState.value = EvaluationMonitoringUiState.Success(
                    monitoring = data,
                    selectedTab = currentTab,
                    isRefreshing = false,
                    actionSuccessMessage = successMsg,
                    actionErrorMessage = errorMsg
                )
            } else {
                if (currentState is EvaluationMonitoringUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false)
                } else {
                    _uiState.value = EvaluationMonitoringUiState.Error(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to load evaluation monitoring"
                    )
                }
            }
        }
    }

    fun setTab(tabIndex: Int) {
        val currentState = _uiState.value as? EvaluationMonitoringUiState.Success ?: return
        _uiState.value = currentState.copy(selectedTab = tabIndex)
    }

    fun finalizeResults(hodId: String? = null) {
        val currentState = _uiState.value as? EvaluationMonitoringUiState.Success ?: return
        viewModelScope.launch {
            val result = repository.finalizeReviewRoundResults(roundId, hodId)
            if (result.isSuccess) {
                val monResult = repository.getRoundEvaluationMonitoring(roundId)
                val data = monResult.getOrNull() ?: currentState.monitoring
                _uiState.value = currentState.copy(
                    monitoring = data,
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
        val currentState = _uiState.value as? EvaluationMonitoringUiState.Success ?: return
        viewModelScope.launch {
            val result = repository.publishReviewRoundResults(roundId, hodId)
            if (result.isSuccess) {
                val monResult = repository.getRoundEvaluationMonitoring(roundId)
                val data = monResult.getOrNull() ?: currentState.monitoring
                _uiState.value = currentState.copy(
                    monitoring = data,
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
        val currentState = _uiState.value as? EvaluationMonitoringUiState.Success ?: return
        _uiState.value = currentState.copy(actionSuccessMessage = null, actionErrorMessage = null)
    }

    class Factory(
        private val context: Context,
        private val roundId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val repo = ResultRepositoryImpl(devRolePreferences = devPrefs)
            return EvaluationMonitoringViewModel(repo, roundId) as T
        }
    }
}
