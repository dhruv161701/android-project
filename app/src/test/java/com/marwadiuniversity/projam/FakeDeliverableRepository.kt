package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.DeliverableRepository
import com.marwadiuniversity.projam.model.ProjectDeliverable
import com.marwadiuniversity.projam.model.ProjectDocument
import com.marwadiuniversity.projam.model.ProjectDocumentVersion
import com.marwadiuniversity.projam.model.ProjectSubmission
import com.marwadiuniversity.projam.model.SubmissionReview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeDeliverableRepository : DeliverableRepository {

    val documents = mutableListOf<ProjectDocument>()
    val deliverables = mutableListOf<ProjectDeliverable>()
    val submissions = mutableListOf<ProjectSubmission>()
    val reviews = mutableListOf<SubmissionReview>()

    var isLeader: Boolean = true
    var shouldFail: Boolean = false

    private val docsFlow = MutableStateFlow<List<ProjectDocument>>(emptyList())
    private val delivsFlow = MutableStateFlow<List<ProjectDeliverable>>(emptyList())

    init {
        seedInitialData()
    }

    private fun seedInitialData() {
        val doc1 = ProjectDocument(
            id = "doc_1",
            teamId = "team_alpha",
            projectId = "proj_alpha",
            title = "System Requirements Specification",
            category = "srs",
            description = "Complete SRS for Projam",
            currentVersionId = "ver_1",
            currentVersionNumber = 1,
            fileName = "srs_v1.pdf",
            fileSizeBytes = 3 * 1024 * 1024,
            fileType = "pdf",
            storagePath = "team_alpha/srs_v1.pdf",
            createdBy = "user_student_1",
            creatorName = "Aarav Sharma",
            createdAt = "2026-11-10 10:00:00",
            versions = listOf(
                ProjectDocumentVersion(
                    id = "ver_1",
                    documentId = "doc_1",
                    versionNumber = 1,
                    fileName = "srs_v1.pdf",
                    fileSizeBytes = 3 * 1024 * 1024,
                    fileType = "pdf",
                    storagePath = "team_alpha/srs_v1.pdf",
                    uploadedBy = "user_student_1",
                    uploaderName = "Aarav Sharma",
                    changelog = "Initial version",
                    createdAt = "2026-11-10 10:00:00"
                )
            )
        )
        documents.add(doc1)
        docsFlow.value = documents

        val deliv1 = ProjectDeliverable(
            id = "deliv_1",
            departmentId = "dept_cse",
            departmentName = "Computer Science and Engineering",
            academicPeriodId = "period_2026_odd",
            academicPeriodName = "Fall 2026 - Capstone",
            title = "System Requirements Specification (SRS)",
            description = "Detailed formal specifications covering system architecture and schema.",
            submissionInstructions = "Upload PDF format only.",
            dueDate = "2026-11-20 23:59:00",
            requiredCategory = "srs",
            allowedFormats = listOf("pdf", "docx"),
            maxFileSizeMb = 25,
            isRequired = true,
            allowLateSubmissions = true,
            status = "published"
        )
        deliverables.add(deliv1)
        delivsFlow.value = deliverables
    }

    override fun observeDocuments(teamId: String): Flow<List<ProjectDocument>> = docsFlow
    override fun observeDeliverables(teamId: String): Flow<List<ProjectDeliverable>> = delivsFlow

    override suspend fun getTeamDocuments(teamId: String): Result<List<ProjectDocument>> {
        if (shouldFail) return Result.failure(RuntimeException("Database error"))
        return Result.success(documents.filter { it.teamId == teamId })
    }

    override suspend fun getDocumentDetails(documentId: String): Result<ProjectDocument> {
        val doc = documents.find { it.id == documentId }
            ?: return Result.failure(NoSuchElementException("Document not found"))
        return Result.success(doc)
    }

    override suspend fun uploadProjectDocument(
        teamId: String,
        projectId: String?,
        title: String,
        category: String,
        description: String?,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        fileBytes: ByteArray?
    ): Result<ProjectDocument> {
        if (shouldFail) return Result.failure(RuntimeException("Upload error"))

        val newId = "doc_${System.currentTimeMillis()}"
        val versionId = "ver_${System.currentTimeMillis()}"
        val version = ProjectDocumentVersion(
            id = versionId,
            documentId = newId,
            versionNumber = 1,
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            fileType = fileType,
            storagePath = "$teamId/$fileName",
            uploadedBy = "user_student_1",
            uploaderName = "Aarav Sharma",
            changelog = "Initial version",
            createdAt = "2026-11-18 12:00:00"
        )
        val newDoc = ProjectDocument(
            id = newId,
            teamId = teamId,
            projectId = projectId,
            title = title,
            category = category,
            description = description,
            currentVersionId = versionId,
            currentVersionNumber = 1,
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            fileType = fileType,
            storagePath = "$teamId/$fileName",
            createdBy = "user_student_1",
            creatorName = "Aarav Sharma",
            createdAt = "2026-11-18 12:00:00",
            versions = listOf(version)
        )
        documents.add(0, newDoc)
        docsFlow.value = documents.toList()
        return Result.success(newDoc)
    }

    override suspend fun uploadNewVersion(
        documentId: String,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        changelog: String?,
        fileBytes: ByteArray?
    ): Result<ProjectDocumentVersion> {
        val docIdx = documents.indexOfFirst { it.id == documentId }
        if (docIdx == -1) return Result.failure(NoSuchElementException("Document not found"))
        val doc = documents[docIdx]
        val nextVer = doc.currentVersionNumber + 1
        val newVersion = ProjectDocumentVersion(
            id = "ver_${System.currentTimeMillis()}",
            documentId = documentId,
            versionNumber = nextVer,
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            fileType = fileType,
            storagePath = "${doc.teamId}/$fileName",
            uploadedBy = "user_student_1",
            uploaderName = "Aarav Sharma",
            changelog = changelog,
            createdAt = "2026-11-18 12:05:00"
        )
        val updatedVersions = doc.versions.toMutableList()
        updatedVersions.add(0, newVersion)
        documents[docIdx] = doc.copy(
            currentVersionId = newVersion.id,
            currentVersionNumber = nextVer,
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            fileType = fileType,
            storagePath = newVersion.storagePath,
            versions = updatedVersions
        )
        docsFlow.value = documents.toList()
        return Result.success(newVersion)
    }

    override suspend fun deleteProjectDocument(documentId: String): Result<Unit> {
        documents.removeAll { it.id == documentId }
        docsFlow.value = documents.toList()
        return Result.success(Unit)
    }

    override suspend fun getSignedDocumentUrl(storagePath: String): Result<String> {
        return Result.success("https://mock-supabase.storage.co/project-documents/$storagePath?token=signed123")
    }

    override suspend fun getTeamDeliverables(teamId: String): Result<List<ProjectDeliverable>> {
        if (shouldFail) return Result.failure(RuntimeException("Deliverables error"))
        val teamSubmissions = submissions.filter { it.teamId == teamId }
        val mapped = deliverables.map { d ->
            val sub = teamSubmissions.find { it.deliverableId == d.id }
            d.copy(submission = sub)
        }
        return Result.success(mapped)
    }

    override suspend fun submitDeliverable(
        deliverableId: String,
        teamId: String,
        projectId: String?,
        documentId: String,
        documentVersionId: String
    ): Result<ProjectSubmission> {
        val deliv = deliverables.find { it.id == deliverableId }
            ?: return Result.failure(NoSuchElementException("Deliverable not found"))
        val doc = documents.find { it.id == documentId }
            ?: return Result.failure(NoSuchElementException("Document not found"))
        val version = doc.versions.find { it.id == documentVersionId } ?: doc.versions.first()

        val sub = ProjectSubmission(
            id = "sub_${System.currentTimeMillis()}",
            deliverableId = deliverableId,
            deliverableTitle = deliv.title,
            teamId = teamId,
            teamName = "Team Alpha",
            projectId = projectId,
            projectTitle = "Projam Mobile",
            documentId = documentId,
            documentTitle = doc.title,
            documentVersionId = version.id,
            versionNumber = version.versionNumber,
            fileName = version.fileName,
            fileSizeBytes = version.fileSizeBytes,
            fileType = version.fileType,
            storagePath = version.storagePath,
            submittedBy = "user_student_1",
            submitterName = "Aarav Sharma",
            submittedAt = "2026-11-18 12:10:00",
            isLate = false,
            status = "submitted"
        )
        submissions.removeAll { it.deliverableId == deliverableId && it.teamId == teamId }
        submissions.add(0, sub)
        return Result.success(sub)
    }

    override suspend fun getSubmissionHistory(submissionId: String): Result<List<SubmissionReview>> {
        return Result.success(reviews.filter { it.submissionId == submissionId })
    }

    override suspend fun getGuideSubmissions(
        facultyId: String,
        statusFilter: String?,
        teamId: String?
    ): Result<List<ProjectSubmission>> {
        var list = submissions.toList()
        if (!teamId.isNullOrBlank()) {
            list = list.filter { it.teamId == teamId }
        }
        if (!statusFilter.isNullOrBlank() && !statusFilter.equals("all", ignoreCase = true)) {
            list = list.filter { it.status.equals(statusFilter, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun reviewSubmission(
        submissionId: String,
        action: String,
        feedback: String?
    ): Result<ProjectSubmission> {
        val idx = submissions.indexOfFirst { it.id == submissionId }
        if (idx == -1) return Result.failure(NoSuchElementException("Submission not found"))
        val sub = submissions[idx]
        val newStatus = when (action) {
            "accept" -> "accepted"
            "reject" -> "rejected"
            "request_revision" -> "revision_requested"
            "mark_under_review" -> "under_review"
            else -> "submitted"
        }
        val updated = sub.copy(
            status = newStatus,
            currentReviewFeedback = feedback,
            reviewedBy = "faculty_1",
            reviewerName = "Dr. Rajesh Kumar",
            reviewedAt = "2026-11-18 12:20:00"
        )
        submissions[idx] = updated

        val review = SubmissionReview(
            id = "rev_${System.currentTimeMillis()}",
            submissionId = submissionId,
            reviewerId = "faculty_1",
            reviewerName = "Dr. Rajesh Kumar",
            action = action,
            feedback = feedback,
            documentVersionId = sub.documentVersionId,
            versionNumber = sub.versionNumber,
            createdAt = "2026-11-18 12:20:00"
        )
        reviews.add(0, review)
        return Result.success(updated)
    }

    override suspend fun getHodDeliverables(
        status: String?,
        query: String?
    ): Result<List<ProjectDeliverable>> {
        var list = deliverables.toList()
        if (!status.isNullOrBlank() && !status.equals("all", ignoreCase = true)) {
            list = list.filter { it.status.equals(status, ignoreCase = true) }
        }
        if (!query.isNullOrBlank()) {
            list = list.filter { it.title.contains(query, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun upsertDeliverable(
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
    ): Result<ProjectDeliverable> {
        val targetId = id ?: "deliv_${System.currentTimeMillis()}"
        val deliv = ProjectDeliverable(
            id = targetId,
            departmentId = departmentId,
            departmentName = "Computer Science and Engineering",
            academicPeriodId = periodId,
            academicPeriodName = "Fall 2026 - Capstone",
            title = title,
            description = description,
            submissionInstructions = instructions,
            dueDate = dueDate,
            requiredCategory = requiredCategory,
            allowedFormats = allowedFormats,
            maxFileSizeMb = maxFileSizeMb,
            isRequired = isRequired,
            allowLateSubmissions = allowLate,
            status = status
        )
        deliverables.removeAll { it.id == targetId }
        deliverables.add(0, deliv)
        delivsFlow.value = deliverables.toList()
        return Result.success(deliv)
    }

    override suspend fun isCurrentUserTeamLeader(teamId: String): Boolean = isLeader
}
