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

class TeamDeliverablesViewModel(
    private val repository: DeliverableRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TeamDeliverablesUiState())
    val uiState: StateFlow<TeamDeliverablesUiState> = _uiState.asStateFlow()

    fun loadDeliverables(teamId: String, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val isLeader = repository.isCurrentUserTeamLeader(teamId)
            val delivResult = repository.getTeamDeliverables(teamId)
            val docsResult = repository.getTeamDocuments(teamId)

            _uiState.update { current ->
                val delivs = delivResult.getOrDefault(current.deliverables)
                current.copy(
                    isLoading = false,
                    isTeamLeader = isLeader,
                    deliverables = delivs,
                    availableDocuments = docsResult.getOrDefault(current.availableDocuments),
                    errorMessage = if (delivResult.isFailure && !silent) {
                        delivResult.exceptionOrNull()?.message ?: "Failed to load deliverables"
                    } else null
                )
            }
        }
    }

    fun selectDeliverable(deliverable: ProjectDeliverable) {
        _uiState.update { it.copy(selectedDeliverable = deliverable) }
        deliverable.submission?.id?.let { subId ->
            loadSubmissionHistory(subId)
        }
    }

    fun dismissDeliverableDetails() {
        _uiState.update { it.copy(selectedDeliverable = null, submissionHistory = emptyList()) }
    }

    fun loadSubmissionHistory(submissionId: String) {
        viewModelScope.launch {
            val historyResult = repository.getSubmissionHistory(submissionId)
            _uiState.update { it.copy(submissionHistory = historyResult.getOrDefault(emptyList())) }
        }
    }

    fun submitDeliverable(
        deliverableId: String,
        teamId: String,
        projectId: String?,
        documentId: String,
        documentVersionId: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, errorMessage = null) }
            val result = repository.submitDeliverable(
                deliverableId = deliverableId,
                teamId = teamId,
                projectId = projectId,
                documentId = documentId,
                documentVersionId = documentVersionId
            )
            _uiState.update { current ->
                if (result.isSuccess) {
                    val submission = result.getOrThrow()
                    val updatedDeliverables = current.deliverables.map { deliv ->
                        if (deliv.id == deliverableId) deliv.copy(submission = submission) else deliv
                    }
                    val updatedSelected = current.selectedDeliverable?.let {
                        if (it.id == deliverableId) it.copy(submission = submission) else it
                    }
                    current.copy(
                        isActionLoading = false,
                        deliverables = updatedDeliverables,
                        selectedDeliverable = updatedSelected,
                        actionSuccessMessage = "Deliverable officially submitted!"
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to submit deliverable"
                    )
                }
            }
        }
    }

    fun uploadAndSubmitDeliverable(
        deliverableId: String,
        teamId: String,
        projectId: String?,
        title: String,
        category: String,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        fileBytes: ByteArray?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, errorMessage = null) }
            val uploadResult = repository.uploadProjectDocument(
                teamId = teamId,
                projectId = projectId,
                title = title,
                category = category,
                description = "Uploaded directly for deliverable submission",
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                fileType = fileType,
                fileBytes = fileBytes
            )
            if (uploadResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isActionLoading = false,
                        errorMessage = uploadResult.exceptionOrNull()?.message ?: "Failed to upload document"
                    )
                }
                return@launch
            }
            val newDoc = uploadResult.getOrThrow()
            val versionId = newDoc.currentVersionId ?: newDoc.versions.firstOrNull()?.id ?: ""
            submitDeliverable(
                deliverableId = deliverableId,
                teamId = teamId,
                projectId = projectId,
                documentId = newDoc.id,
                documentVersionId = versionId
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(TeamDeliverablesViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = DeliverableRepositoryImpl(devRolePreferences = prefs)
                return TeamDeliverablesViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
