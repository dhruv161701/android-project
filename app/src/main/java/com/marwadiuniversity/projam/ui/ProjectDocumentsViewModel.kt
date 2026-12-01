package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DeliverableRepository
import com.marwadiuniversity.projam.data.DeliverableRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.model.ProjectDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class ProjectDocumentsViewModel(
    private val repository: DeliverableRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectDocumentsUiState())
    val uiState: StateFlow<ProjectDocumentsUiState> = _uiState.asStateFlow()

    fun loadDocuments(teamId: String, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val isLeader = repository.isCurrentUserTeamLeader(teamId)
            val docsResult = repository.getTeamDocuments(teamId)

            _uiState.update { current ->
                val docs = docsResult.getOrDefault(current.documents)
                current.copy(
                    isLoading = false,
                    isTeamLeader = isLeader,
                    documents = docs,
                    filteredDocuments = filterDocuments(docs, current.selectedCategory, current.searchQuery),
                    errorMessage = if (docsResult.isFailure && !silent) {
                        docsResult.exceptionOrNull()?.message ?: "Failed to load project documents"
                    } else null
                )
            }
        }
    }

    fun selectCategory(category: String?) {
        _uiState.update { current ->
            current.copy(
                selectedCategory = category,
                filteredDocuments = filterDocuments(current.documents, category, current.searchQuery)
            )
        }
    }

    fun searchDocuments(query: String) {
        _uiState.update { current ->
            current.copy(
                searchQuery = query,
                filteredDocuments = filterDocuments(current.documents, current.selectedCategory, query)
            )
        }
    }

    fun selectDocument(doc: ProjectDocument) {
        _uiState.update { it.copy(selectedDocument = doc, selectedDocumentVersions = doc.versions) }
        loadDocumentSignedUrl(doc.storagePath)
    }

    fun dismissDocumentDetails() {
        _uiState.update { it.copy(selectedDocument = null, signedUrlForPreview = null) }
    }

    fun loadDocumentSignedUrl(storagePath: String) {
        viewModelScope.launch {
            val urlResult = repository.getSignedDocumentUrl(storagePath)
            _uiState.update { it.copy(signedUrlForPreview = urlResult.getOrNull()) }
        }
    }

    suspend fun getSignedUrl(storagePath: String): String? {
        return repository.getSignedDocumentUrl(storagePath).getOrNull()
    }

    fun uploadDocument(
        teamId: String,
        projectId: String?,
        title: String,
        category: String,
        description: String?,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        fileBytes: ByteArray?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, errorMessage = null) }
            val result = repository.uploadProjectDocument(
                teamId = teamId,
                projectId = projectId,
                title = title,
                category = category,
                description = description,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                fileType = fileType,
                fileBytes = fileBytes
            )
            _uiState.update { current ->
                if (result.isSuccess) {
                    val newDoc = result.getOrThrow()
                    val updatedDocs = current.documents.toMutableList()
                    updatedDocs.removeAll { it.id == newDoc.id }
                    updatedDocs.add(0, newDoc)
                    current.copy(
                        isActionLoading = false,
                        documents = updatedDocs,
                        filteredDocuments = filterDocuments(updatedDocs, current.selectedCategory, current.searchQuery),
                        actionSuccessMessage = "Document '${newDoc.title}' uploaded successfully!"
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to upload document"
                    )
                }
            }
        }
    }

    fun uploadNewVersion(
        documentId: String,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        changelog: String?,
        fileBytes: ByteArray?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, errorMessage = null) }
            val result = repository.uploadNewVersion(
                documentId = documentId,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                fileType = fileType,
                changelog = changelog,
                fileBytes = fileBytes
            )
            _uiState.update { current ->
                if (result.isSuccess) {
                    val newVersion = result.getOrThrow()
                    val selected = current.selectedDocument
                    val updatedSelected = if (selected?.id == documentId) {
                        val updatedVers = selected.versions.toMutableList()
                        updatedVers.add(0, newVersion)
                        selected.copy(
                            currentVersionId = newVersion.id,
                            currentVersionNumber = newVersion.versionNumber,
                            fileName = newVersion.fileName,
                            fileSizeBytes = newVersion.fileSizeBytes,
                            fileType = newVersion.fileType,
                            storagePath = newVersion.storagePath,
                            versions = updatedVers
                        )
                    } else selected

                    current.copy(
                        isActionLoading = false,
                        selectedDocument = updatedSelected,
                        selectedDocumentVersions = updatedSelected?.versions ?: emptyList(),
                        actionSuccessMessage = "New version (v${newVersion.versionNumber}) uploaded successfully!"
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to upload new version"
                    )
                }
            }
        }
    }

    fun getDownloadUrl(storagePath: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val result = repository.getSignedDocumentUrl(storagePath)
            onResult(result.getOrNull())
        }
    }

    fun deleteDocument(documentId: String, teamId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, errorMessage = null) }
            val result = repository.deleteProjectDocument(documentId)
            _uiState.update { current ->
                if (result.isSuccess) {
                    val updatedDocs = current.documents.filterNot { it.id == documentId }
                    current.copy(
                        isActionLoading = false,
                        selectedDocument = null,
                        documents = updatedDocs,
                        filteredDocuments = filterDocuments(updatedDocs, current.selectedCategory, current.searchQuery),
                        actionSuccessMessage = "Document deleted."
                    )
                } else {
                    current.copy(
                        isActionLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to delete document"
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    private fun filterDocuments(
        docs: List<ProjectDocument>,
        category: String?,
        query: String
    ): List<ProjectDocument> {
        val q = query.trim().lowercase(Locale.ROOT)
        return docs.filter { doc ->
            val matchesCategory = category.isNullOrBlank() || category.equals("all", ignoreCase = true) || doc.category.equals(category, ignoreCase = true)
            val matchesQuery = q.isEmpty() || doc.title.lowercase(Locale.ROOT).contains(q) ||
                    doc.fileName.lowercase(Locale.ROOT).contains(q) ||
                    (doc.description?.lowercase(Locale.ROOT)?.contains(q) == true)
            matchesCategory && matchesQuery
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ProjectDocumentsViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = DeliverableRepositoryImpl(devRolePreferences = prefs)
                return ProjectDocumentsViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
