package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.ProjectDeliverable
import com.marwadiuniversity.projam.model.ProjectDocument
import com.marwadiuniversity.projam.model.ProjectDocumentVersion
import com.marwadiuniversity.projam.model.ProjectSubmission
import com.marwadiuniversity.projam.model.SubmissionReview
import kotlinx.coroutines.flow.Flow

interface DeliverableRepository {
    fun observeDocuments(teamId: String): Flow<List<ProjectDocument>>
    fun observeDeliverables(teamId: String): Flow<List<ProjectDeliverable>>

    suspend fun getTeamDocuments(teamId: String): Result<List<ProjectDocument>>
    suspend fun getDocumentDetails(documentId: String): Result<ProjectDocument>
    suspend fun uploadProjectDocument(
        teamId: String,
        projectId: String?,
        title: String,
        category: String,
        description: String?,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        fileBytes: ByteArray? = null
    ): Result<ProjectDocument>

    suspend fun uploadNewVersion(
        documentId: String,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        changelog: String?,
        fileBytes: ByteArray? = null
    ): Result<ProjectDocumentVersion>

    suspend fun deleteProjectDocument(documentId: String): Result<Unit>
    suspend fun getSignedDocumentUrl(storagePath: String): Result<String>

    suspend fun getTeamDeliverables(teamId: String): Result<List<ProjectDeliverable>>
    suspend fun submitDeliverable(
        deliverableId: String,
        teamId: String,
        projectId: String?,
        documentId: String,
        documentVersionId: String
    ): Result<ProjectSubmission>

    suspend fun getSubmissionHistory(submissionId: String): Result<List<SubmissionReview>>
    suspend fun getGuideSubmissions(
        facultyId: String,
        statusFilter: String? = null,
        teamId: String? = null
    ): Result<List<ProjectSubmission>>

    suspend fun reviewSubmission(
        submissionId: String,
        action: String,
        feedback: String?
    ): Result<ProjectSubmission>

    suspend fun getHodDeliverables(
        status: String? = null,
        query: String? = null
    ): Result<List<ProjectDeliverable>>

    suspend fun upsertDeliverable(
        id: String?,
        title: String,
        description: String?,
        instructions: String?,
        dueDate: String,
        requiredCategory: String,
        allowedFormats: List<String>,
        maxFileSizeMb: Int,
        isRequired: Boolean,
        allowLate: Boolean,
        status: String,
        departmentId: String?,
        periodId: String?
    ): Result<ProjectDeliverable>

    suspend fun isCurrentUserTeamLeader(teamId: String): Boolean
}
