package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.ProjectDeliverable
import com.marwadiuniversity.projam.model.ProjectDocument
import com.marwadiuniversity.projam.model.SubmissionReview

data class TeamDeliverablesUiState(
    val isLoading: Boolean = false,
    val isActionLoading: Boolean = false,
    val deliverables: List<ProjectDeliverable> = emptyList(),
    val selectedDeliverable: ProjectDeliverable? = null,
    val isTeamLeader: Boolean = false,
    val availableDocuments: List<ProjectDocument> = emptyList(),
    val submissionHistory: List<SubmissionReview> = emptyList(),
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
