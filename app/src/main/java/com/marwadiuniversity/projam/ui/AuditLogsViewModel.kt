package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.data.AnalyticsRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.AuditLogItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class AuditLogsViewModel(
    private val repository: AnalyticsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuditLogsUiState>(AuditLogsUiState.Loading)
    val uiState: StateFlow<AuditLogsUiState> = _uiState.asStateFlow()

    private var currentActionFilter: String = "ALL"
    private var currentEntityFilter: String = "ALL"
    private var currentSearchQuery: String = ""

    init {
        loadData()
        observeRealtime()
    }

    private fun observeRealtime() {
        repository.observeAnalyticsRealtime()
            .onEach {
                loadData(silent = true)
            }
            .launchIn(viewModelScope)
    }

    fun loadData(silent: Boolean = false) {
        val currentState = _uiState.value
        if (!silent && currentState !is AuditLogsUiState.Success) {
            _uiState.value = AuditLogsUiState.Loading
        } else if (currentState is AuditLogsUiState.Success) {
            _uiState.value = currentState.copy(isRefreshing = true, errorMessage = null)
        }

        viewModelScope.launch {
            val logsResult = repository.getAuditLogs(
                query = if (currentSearchQuery.isBlank()) null else currentSearchQuery,
                actionFilter = if (currentActionFilter == "ALL") null else currentActionFilter,
                entityFilter = if (currentEntityFilter == "ALL") null else currentEntityFilter
            )

            if (logsResult.isSuccess) {
                val list = logsResult.getOrNull() ?: emptyList()
                val filtered = applyLocalFilters(list, currentSearchQuery, currentActionFilter, currentEntityFilter)
                _uiState.value = AuditLogsUiState.Success(
                    allLogs = list,
                    filteredLogs = filtered,
                    selectedLog = (currentState as? AuditLogsUiState.Success)?.selectedLog,
                    actionFilter = currentActionFilter,
                    entityFilter = currentEntityFilter,
                    searchQuery = currentSearchQuery,
                    isRefreshing = false,
                    errorMessage = null
                )
            } else {
                val errorMsg = logsResult.exceptionOrNull()?.localizedMessage ?: "Failed to load audit logs."
                if (currentState is AuditLogsUiState.Success) {
                    _uiState.value = currentState.copy(isRefreshing = false, errorMessage = errorMsg)
                } else {
                    _uiState.value = AuditLogsUiState.Error(errorMsg)
                }
            }
        }
    }

    private fun applyLocalFilters(
        list: List<AuditLogItem>,
        query: String,
        action: String,
        entity: String
    ): List<AuditLogItem> {
        var result = list
        if (action != "ALL") {
            result = result.filter { it.action.equals(action, ignoreCase = true) }
        }
        if (entity != "ALL") {
            result = result.filter { it.targetType.equals(entity, ignoreCase = true) }
        }
        if (query.isNotBlank()) {
            val q = query.trim()
            result = result.filter {
                it.action.contains(q, ignoreCase = true) ||
                    it.targetType.contains(q, ignoreCase = true) ||
                    it.actorName.contains(q, ignoreCase = true) ||
                    it.details.contains(q, ignoreCase = true)
            }
        }
        return result
    }

    fun setSearchQuery(query: String) {
        currentSearchQuery = query
        updateFilteredState()
    }

    fun setActionFilter(action: String) {
        currentActionFilter = action
        updateFilteredState()
    }

    fun setEntityFilter(entity: String) {
        currentEntityFilter = entity
        updateFilteredState()
    }

    fun selectLog(item: AuditLogItem?) {
        val currentState = _uiState.value as? AuditLogsUiState.Success ?: return
        _uiState.value = currentState.copy(selectedLog = item)
    }

    private fun updateFilteredState() {
        val currentState = _uiState.value as? AuditLogsUiState.Success ?: return
        val filtered = applyLocalFilters(
            currentState.allLogs,
            currentSearchQuery,
            currentActionFilter,
            currentEntityFilter
        )
        _uiState.value = currentState.copy(
            filteredLogs = filtered,
            searchQuery = currentSearchQuery,
            actionFilter = currentActionFilter,
            entityFilter = currentEntityFilter
        )
    }

    fun refresh() {
        loadData(silent = true)
    }

    class Factory(
        private val context: Context
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val repo = AnalyticsRepositoryImpl(devRolePreferences = devPrefs)
            return AuditLogsViewModel(repo) as T
        }
    }
}
