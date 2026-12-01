package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.ProjectDocument
import com.marwadiuniversity.projam.model.ProjectDocumentVersion

data class ProjectDocumentsUiState(
    val isLoading: Boolean = false,
    val isActionLoading: Boolean = false,
    val documents: List<ProjectDocument> = emptyList(),
    val filteredDocuments: List<ProjectDocument> = emptyList(),
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isTeamLeader: Boolean = false,
    val selectedDocument: ProjectDocument? = null,
    val selectedDocumentVersions: List<ProjectDocumentVersion> = emptyList(),
    val signedUrlForPreview: String? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
