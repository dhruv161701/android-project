package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.ProjectSubmission
import com.marwadiuniversity.projam.model.SubmissionReview

data class GuideDeliverablesUiState(
    val isLoading: Boolean = false,
    val isActionLoading: Boolean = false,
    val submissions: List<ProjectSubmission> = emptyList(),
    val filteredSubmissions: List<ProjectSubmission> = emptyList(),
    val selectedStatusFilter: String? = null,
    val selectedSubmission: ProjectSubmission? = null,
    val submissionHistory: List<SubmissionReview> = emptyList(),
    val signedPreviewUrl: String? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
