package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AuditLogItem

sealed class AuditLogsUiState {
    object Loading : AuditLogsUiState()

    data class Success(
        val allLogs: List<AuditLogItem> = emptyList(),
        val filteredLogs: List<AuditLogItem> = emptyList(),
        val selectedLog: AuditLogItem? = null,
        val actionFilter: String = "ALL",
        val entityFilter: String = "ALL",
        val searchQuery: String = "",
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null
    ) : AuditLogsUiState() {
        val totalLogsCount: Int get() = allLogs.size
    }

    data class Error(val message: String) : AuditLogsUiState()
}
