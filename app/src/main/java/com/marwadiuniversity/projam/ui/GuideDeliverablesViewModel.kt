package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DeliverableRepository
import com.marwadiuniversity.projam.data.DeliverableRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.ProjectSubmission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GuideDeliverablesViewModel(
    private val repository: DeliverableRepository,
    private val facultyId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(GuideDeliverablesUiState())
    val uiState: StateFlow<GuideDeliverablesUiState> = _uiState.asStateFlow()

    init {
        loadSubmissions()
    }

    fun loadSubmissions(statusFilter: String? = _uiState.value.selectedStatusFilter, teamId: String? = null, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val result = repository.getGuideSubmissions(facultyId, statusFilter, teamId)

            _uiState.update { current ->
                val list = result.getOrDefault(current.submissions)
                current.copy(
                    isLoading = false,
                    submissions = list,
                    filteredSubmissions = filterSubmissions(list, current.selectedStatusFilter),
                    errorMessage = if (result.isFailure && !silent) {
                        result.exceptionOrNull()?.message ?: "Failed to load submissions"
                    } else null
                )
            }
        }
    }

    fun setStatusFilter(status: String?) {
        _uiState.update { current ->
            current.copy(
                selectedStatusFilter = status,
                filteredSubmissions = filterSubmissions(current.submissions, status)
            )
        }
    }

    fun selectSubmission(submission: ProjectSubmission) {
        _uiState.update { it.copy(selectedSubmission = submission) }
        loadSubmissionHistory(submission.id)
        loadSignedPreview(submission.storagePath)
    }

    fun dismissSubmissionDetails() {
        _uiState.update { it.copy(selectedSubmission = null, signedPreviewUrl = null, submissionHistory = emptyList()) }
    }

    fun loadSubmissionHistory(submissionId: String) {
        viewModelScope.launch {
            val historyResult = repository.getSubmissionHistory(submissionId)
            _uiState.update { it.copy(submissionHistory = historyResult.getOrDefault(emptyList())) }
        }
    }

    fun loadSignedPreview(storagePath: String) {
        viewModelScope.launch {
            val urlResult = repository.getSignedDocumentUrl(storagePath)
            _uiState.update { it.copy(signedPreviewUrl = urlResult.getOrNull()) }
        }
    }

    suspend fun getSignedUrl(storagePath: String): String? {
        return repository.getSignedDocumentUrl(storagePath).getOrNull()
    }

    fun reviewSubmission(submissionId: String, action: String, feedback: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, errorMessage = null) }
            val result = repository.reviewSubmission(submissionId, action, feedback)
            _uiState.update { current ->
                if (result.isSuccess) {
                    val updatedSubmission = result.getOrThrow()
                    val updatedList = current.submissions.map {
                        if (it.id == submissionId) updatedSubmission else it
                    }
                    val msg = when (action) {
                        "accept" -> "Submission accepted!"
                        "reject" -> "Submission rejected."
                        "request_revision" -> "Revision requested."
                        "mark_under_review" -> "Marked as under review."
                        else -> "Review updated."
                    }
                    current.copy(
                        isActionLoading = false,
                        submissions = updatedList,
                        filteredSubmissions = filterSubmissions(updatedList, current.selectedStatusFilter),
                        selectedSubmission = if (current.selectedSubmission?.id == submissionId) updatedSubmission else current.selectedSubmission,
                        actionSuccessMessage = msg
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to record review"
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    private fun filterSubmissions(list: List<ProjectSubmission>, status: String?): List<ProjectSubmission> {
        if (status.isNullOrBlank() || status.equals("all", ignoreCase = true)) return list
        return list.filter { it.status.equals(status, ignoreCase = true) || (status.equals("late", ignoreCase = true) && it.isLate) }
    }

    class Factory(private val context: Context, private val facultyId: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(GuideDeliverablesViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = DeliverableRepositoryImpl(devRolePreferences = prefs)
                return GuideDeliverablesViewModel(repo, facultyId) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
