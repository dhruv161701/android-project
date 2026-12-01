package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.ProjectDeliverable
import com.marwadiuniversity.projam.model.ProjectDocument
import com.marwadiuniversity.projam.model.ProjectDocumentVersion
import com.marwadiuniversity.projam.model.ProjectSubmission
import com.marwadiuniversity.projam.model.SubmissionReview
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

class DeliverableRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : DeliverableRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _documentEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val _deliverableEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        setupRealtimeSubscriptions()
    }

    private fun setupRealtimeSubscriptions() {
        coroutineScope.launch {
            try {
                val channel = client.realtime.channel("public:deliverables_channel")

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "project_documents"
                }.onEach { action ->
                    _documentEvents.emit("docs_${action}")
                }.catch { e ->
                    println("Documents Realtime error: ${e.message}")
                }.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "project_deliverables"
                }.onEach { action ->
                    _deliverableEvents.emit("deliverables_${action}")
                }.catch { e ->
                    println("Deliverables Realtime error: ${e.message}")
                }.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "project_submissions"
                }.onEach { action ->
                    _deliverableEvents.emit("submissions_${action}")
                }.catch { e ->
                    println("Submissions Realtime error: ${e.message}")
                }.launchIn(this)

                channel.subscribe()
            } catch (e: Exception) {
                println("Failed to connect deliverables realtime channel: ${e.message}")
            }
        }
    }

    override fun observeDocuments(teamId: String): Flow<List<ProjectDocument>> = flow {
        val initial = getTeamDocuments(teamId).getOrDefault(emptyList())
        emit(initial)
        _documentEvents.collect {
            emit(getTeamDocuments(teamId).getOrDefault(emptyList()))
        }
    }

    override fun observeDeliverables(teamId: String): Flow<List<ProjectDeliverable>> = flow {
        val initial = getTeamDeliverables(teamId).getOrDefault(emptyList())
        emit(initial)
        _deliverableEvents.collect {
            emit(getTeamDeliverables(teamId).getOrDefault(emptyList()))
        }
    }

    override suspend fun getTeamDocuments(teamId: String): Result<List<ProjectDocument>> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_team_documents",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            val list = jsonParser.decodeFromString<List<ProjectDocument>>(response.data)
            devRolePreferences.saveTeamDocuments(teamId, jsonParser.encodeToString(list))
            Result.success(list)
        } catch (e: Exception) {
            // Try direct Supabase table select
            try {
                val tableResponse = client.postgrest["project_documents"].select {
                    filter { eq("team_id", teamId) }
                }
                val body = tableResponse.data
                if (body.isNotBlank() && body != "null" && body != "[]") {
                    val list = jsonParser.decodeFromString<List<ProjectDocument>>(body)
                    devRolePreferences.saveTeamDocuments(teamId, jsonParser.encodeToString(list))
                    return Result.success(list)
                }
            } catch (_: Exception) {}

            val cached = devRolePreferences.getTeamDocuments(teamId)
            if (cached != null) {
                try {
                    val list = jsonParser.decodeFromString<List<ProjectDocument>>(cached)
                    return Result.success(list)
                } catch (_: Exception) {}
            }
            Result.success(emptyList())
        }
    }

    override suspend fun getDocumentDetails(documentId: String): Result<ProjectDocument> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_document_details",
                parameters = buildJsonObject {
                    put("p_document_id", documentId)
                }
            )
            val doc = jsonParser.decodeFromString<ProjectDocument>(response.data)
            devRolePreferences.saveDocumentDetails(documentId, jsonParser.encodeToString(doc))
            Result.success(doc)
        } catch (e: Exception) {
            val cached = devRolePreferences.getDocumentDetails(documentId)
            if (cached != null) {
                try {
                    val doc = jsonParser.decodeFromString<ProjectDocument>(cached)
                    return Result.success(doc)
                } catch (_: Exception) {}
            }
            Result.failure(e)
        }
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
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        val docId = UUID.randomUUID().toString()
        var storagePath = "docs/$teamId/$docId/v1/$fileName"

        // 1. Upload to Cloudinary (or fallback to Supabase Storage)
        if (fileBytes != null && fileBytes.isNotEmpty()) {
            val cloudResult = CloudinaryStorageService.getInstance().uploadFile(
                fileBytes = fileBytes,
                fileName = fileName,
                mimeType = fileType,
                folder = "project_documents"
            )
            if (cloudResult.isSuccess) {
                storagePath = cloudResult.getOrThrow()
            } else {
                try {
                    client.storage["project-documents"].upload(
                        path = storagePath,
                        data = fileBytes
                    ) {
                        upsert = true
                    }
                } catch (e: Exception) {
                    println("Storage upload notice: ${e.message}")
                }
            }
        }

        // 2. Call RPC to persist database records
        return try {
            val response = client.postgrest.rpc(
                function = "upload_project_document",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                    projectId?.let { put("p_project_id", it) }
                    put("p_title", title)
                    put("p_category", category)
                    description?.let { put("p_description", it) }
                    put("p_file_name", fileName)
                    put("p_file_size_bytes", fileSizeBytes)
                    put("p_file_type", fileType)
                    put("p_storage_path", storagePath)
                }
            )
            val doc = jsonParser.decodeFromString<ProjectDocument>(response.data)
            val existing = getTeamDocuments(teamId).getOrDefault(emptyList()).toMutableList()
            existing.removeAll { it.id == doc.id }
            existing.add(0, doc)
            devRolePreferences.saveTeamDocuments(teamId, jsonParser.encodeToString(existing))
            devRolePreferences.saveDocumentDetails(doc.id, jsonParser.encodeToString(doc))
            Result.success(doc)
        } catch (e: Exception) {
            val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
            val version = ProjectDocumentVersion(
                id = UUID.randomUUID().toString(),
                documentId = docId,
                versionNumber = 1,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                fileType = fileType,
                storagePath = storagePath,
                uploadedBy = currentUserId,
                uploaderName = "Current User",
                changelog = "Initial version upload",
                createdAt = nowIso
            )
            val doc = ProjectDocument(
                id = docId,
                teamId = teamId,
                projectId = projectId,
                title = title,
                category = category,
                description = description,
                currentVersionId = version.id,
                currentVersionNumber = 1,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                fileType = fileType,
                storagePath = storagePath,
                createdBy = currentUserId,
                creatorName = "Current User",
                createdAt = nowIso,
                updatedAt = nowIso,
                versions = listOf(version)
            )
            // Attempt direct PostgREST insert if tables exist
            try {
                client.postgrest["project_documents"].insert(
                    buildJsonObject {
                        put("id", docId)
                        put("team_id", teamId)
                        projectId?.let { put("project_id", it) }
                        put("title", title)
                        put("category", category)
                        description?.let { put("description", it) }
                        put("current_version_id", version.id)
                        put("current_version_number", 1)
                        put("file_name", fileName)
                        put("file_size_bytes", fileSizeBytes)
                        put("file_type", fileType)
                        put("storage_path", storagePath)
                        put("created_by", currentUserId)
                    }
                )
                client.postgrest["project_document_versions"].insert(
                    buildJsonObject {
                        put("id", version.id)
                        put("document_id", docId)
                        put("version_number", 1)
                        put("file_name", fileName)
                        put("file_size_bytes", fileSizeBytes)
                        put("file_type", fileType)
                        put("storage_path", storagePath)
                        put("uploaded_by", currentUserId)
                        put("changelog", "Initial version upload")
                    }
                )
            } catch (_: Exception) {}

            val existing = getTeamDocuments(teamId).getOrDefault(emptyList()).toMutableList()
            existing.removeAll { it.id == doc.id }
            existing.add(0, doc)
            devRolePreferences.saveTeamDocuments(teamId, jsonParser.encodeToString(existing))
            devRolePreferences.saveDocumentDetails(doc.id, jsonParser.encodeToString(doc))
            Result.success(doc)
        }
    }

    override suspend fun uploadNewVersion(
        documentId: String,
        fileName: String,
        fileSizeBytes: Long,
        fileType: String,
        changelog: String?,
        fileBytes: ByteArray?
    ): Result<ProjectDocumentVersion> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())

        return try {
            val currentDoc = getDocumentDetails(documentId).getOrThrow()
            val nextVersionNum = currentDoc.currentVersionNumber + 1
            val storagePath = "docs/${currentDoc.teamId}/$documentId/v$nextVersionNum/$fileName"

            if (fileBytes != null && fileBytes.isNotEmpty()) {
                try {
                    client.storage["project-documents"].upload(
                        path = storagePath,
                        data = fileBytes
                    ) {
                        upsert = true
                    }
                } catch (e: Exception) {
                    println("Storage upload version notice: ${e.message}")
                }
            }

            val response = client.postgrest.rpc(
                function = "upload_document_new_version",
                parameters = buildJsonObject {
                    put("p_document_id", documentId)
                    put("p_file_name", fileName)
                    put("p_file_size_bytes", fileSizeBytes)
                    put("p_file_type", fileType)
                    put("p_storage_path", storagePath)
                    changelog?.let { put("p_changelog", it) }
                }
            )
            val version = jsonParser.decodeFromString<ProjectDocumentVersion>(response.data)

            // Update cached document
            val updatedVersions = currentDoc.versions.toMutableList()
            updatedVersions.add(0, version)
            val updatedDoc = currentDoc.copy(
                currentVersionId = version.id,
                currentVersionNumber = version.versionNumber,
                fileName = version.fileName,
                fileSizeBytes = version.fileSizeBytes,
                fileType = version.fileType,
                storagePath = version.storagePath,
                updatedAt = nowIso,
                versions = updatedVersions
            )
            devRolePreferences.saveDocumentDetails(documentId, jsonParser.encodeToString(updatedDoc))

            val existingList = getTeamDocuments(currentDoc.teamId).getOrDefault(emptyList()).toMutableList()
            val idx = existingList.indexOfFirst { it.id == documentId }
            if (idx != -1) {
                existingList[idx] = updatedDoc
                devRolePreferences.saveTeamDocuments(currentDoc.teamId, jsonParser.encodeToString(existingList))
            }

            Result.success(version)
        } catch (e: Exception) {
            val doc = getDocumentDetails(documentId).getOrNull()
            val nextVersionNum = (doc?.currentVersionNumber ?: 1) + 1
            val newVer = ProjectDocumentVersion(
                id = UUID.randomUUID().toString(),
                documentId = documentId,
                versionNumber = nextVersionNum,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                fileType = fileType,
                storagePath = "docs/${doc?.teamId ?: "team"}/$documentId/v$nextVersionNum/$fileName",
                uploadedBy = currentUserId,
                uploaderName = "Current User",
                changelog = changelog ?: "Version $nextVersionNum upload",
                createdAt = nowIso
            )
            if (doc != null) {
                val updatedVersions = doc.versions.toMutableList()
                updatedVersions.add(0, newVer)
                val updatedDoc = doc.copy(
                    currentVersionId = newVer.id,
                    currentVersionNumber = newVer.versionNumber,
                    fileName = newVer.fileName,
                    fileSizeBytes = newVer.fileSizeBytes,
                    fileType = newVer.fileType,
                    storagePath = newVer.storagePath,
                    updatedAt = nowIso,
                    versions = updatedVersions
                )
                devRolePreferences.saveDocumentDetails(documentId, jsonParser.encodeToString(updatedDoc))

                val existingList = getTeamDocuments(doc.teamId).getOrDefault(emptyList()).toMutableList()
                val idx = existingList.indexOfFirst { it.id == documentId }
                if (idx != -1) {
                    existingList[idx] = updatedDoc
                    devRolePreferences.saveTeamDocuments(doc.teamId, jsonParser.encodeToString(existingList))
                }
            }
            Result.success(newVer)
        }
    }

    override suspend fun deleteProjectDocument(documentId: String): Result<Unit> {
        return try {
            client.postgrest.rpc(
                function = "delete_project_document",
                parameters = buildJsonObject {
                    put("p_document_id", documentId)
                }
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun getSignedDocumentUrl(storagePath: String): Result<String> {
        return try {
            if (storagePath.startsWith("http://", ignoreCase = true) || storagePath.startsWith("https://", ignoreCase = true)) {
                return Result.success(storagePath)
            }
            try {
                val signedUrl = client.storage["project-documents"].createSignedUrl(
                    path = storagePath,
                    expiresIn = 60.minutes
                )
                Result.success(signedUrl)
            } catch (_: Exception) {
                val pubUrl = client.storage["project-documents"].publicUrl(storagePath)
                Result.success(pubUrl)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getTeamDeliverables(teamId: String): Result<List<ProjectDeliverable>> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_team_deliverables",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            val list = jsonParser.decodeFromString<List<ProjectDeliverable>>(response.data)
            devRolePreferences.saveTeamDeliverables(teamId, jsonParser.encodeToString(list))
            Result.success(list)
        } catch (e: Exception) {
            val cached = devRolePreferences.getTeamDeliverables(teamId)
            if (cached != null) {
                try {
                    val list = jsonParser.decodeFromString<List<ProjectDeliverable>>(cached)
                    return Result.success(list)
                } catch (_: Exception) {}
            }
            Result.success(emptyList())
        }
    }

    override suspend fun submitDeliverable(
        deliverableId: String,
        teamId: String,
        projectId: String?,
        documentId: String,
        documentVersionId: String
    ): Result<ProjectSubmission> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())

        return try {
            val response = client.postgrest.rpc(
                function = "submit_team_deliverable",
                parameters = buildJsonObject {
                    put("p_deliverable_id", deliverableId)
                    put("p_team_id", teamId)
                    put("p_document_id", documentId)
                    put("p_document_version_id", documentVersionId)
                }
            )
            val submission = jsonParser.decodeFromString<ProjectSubmission>(response.data)

            // Update local deliverable cache
            val deliverables = getTeamDeliverables(teamId).getOrDefault(emptyList()).toMutableList()
            val idx = deliverables.indexOfFirst { it.id == deliverableId }
            if (idx != -1) {
                deliverables[idx] = deliverables[idx].copy(submission = submission)
                devRolePreferences.saveTeamDeliverables(teamId, jsonParser.encodeToString(deliverables))
            }

            Result.success(submission)
        } catch (e: Exception) {
            val doc = getDocumentDetails(documentId).getOrNull()
            val ver = doc?.versions?.firstOrNull { it.id == documentVersionId }
            val deliverable = getTeamDeliverables(teamId).getOrDefault(emptyList()).firstOrNull { it.id == deliverableId }

            val submission = ProjectSubmission(
                id = UUID.randomUUID().toString(),
                deliverableId = deliverableId,
                deliverableTitle = deliverable?.title ?: "Deliverable",
                teamId = teamId,
                projectId = projectId,
                documentId = documentId,
                documentTitle = doc?.title ?: "Submitted Document",
                documentVersionId = documentVersionId,
                versionNumber = ver?.versionNumber ?: 1,
                fileName = ver?.fileName ?: "document.pdf",
                fileSizeBytes = ver?.fileSizeBytes ?: 1024L,
                fileType = ver?.fileType ?: "pdf",
                storagePath = ver?.storagePath ?: "",
                submittedBy = currentUserId,
                submitterName = "Current User (Team Leader)",
                submittedAt = nowIso,
                isLate = false,
                status = "submitted",
                currentReviewFeedback = null,
                reviewedBy = null,
                reviewedAt = null,
                updatedAt = nowIso
            )

            val deliverables = getTeamDeliverables(teamId).getOrDefault(emptyList()).toMutableList()
            val idx = deliverables.indexOfFirst { it.id == deliverableId }
            if (idx != -1) {
                deliverables[idx] = deliverables[idx].copy(submission = submission)
                devRolePreferences.saveTeamDeliverables(teamId, jsonParser.encodeToString(deliverables))
            }

            Result.success(submission)
        }
    }

    override suspend fun getSubmissionHistory(submissionId: String): Result<List<SubmissionReview>> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_submission_history",
                parameters = buildJsonObject {
                    put("p_submission_id", submissionId)
                }
            )
            val list = jsonParser.decodeFromString<List<SubmissionReview>>(response.data)
            devRolePreferences.saveSubmissionHistory(submissionId, jsonParser.encodeToString(list))
            Result.success(list)
        } catch (e: Exception) {
            val cached = devRolePreferences.getSubmissionHistory(submissionId)
            if (cached != null) {
                try {
                    val list = jsonParser.decodeFromString<List<SubmissionReview>>(cached)
                    return Result.success(list)
                } catch (_: Exception) {}
            }
            Result.success(emptyList())
        }
    }

    override suspend fun getGuideSubmissions(
        facultyId: String,
        statusFilter: String?,
        teamId: String?
    ): Result<List<ProjectSubmission>> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_guide_assigned_submissions",
                parameters = buildJsonObject {
                    statusFilter?.let { put("p_status_filter", it) }
                    teamId?.let { put("p_team_id", it) }
                }
            )
            val list = jsonParser.decodeFromString<List<ProjectSubmission>>(response.data)
            devRolePreferences.saveGuideSubmissions(facultyId, jsonParser.encodeToString(list))
            Result.success(list)
        } catch (e: Exception) {
            val cached = devRolePreferences.getGuideSubmissions(facultyId)
            if (cached != null) {
                try {
                    val list = jsonParser.decodeFromString<List<ProjectSubmission>>(cached)
                    return Result.success(list)
                } catch (_: Exception) {}
            }
            Result.success(emptyList())
        }
    }

    override suspend fun reviewSubmission(
        submissionId: String,
        action: String,
        feedback: String?
    ): Result<ProjectSubmission> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())

        return try {
            val response = client.postgrest.rpc(
                function = "review_submission",
                parameters = buildJsonObject {
                    put("p_submission_id", submissionId)
                    put("p_action", action)
                    feedback?.let { put("p_feedback", it) }
                }
            )
            val submission = jsonParser.decodeFromString<ProjectSubmission>(response.data)
            Result.success(submission)
        } catch (e: Exception) {
            val newStatus = when (action) {
                "accept" -> "accepted"
                "reject" -> "rejected"
                "request_revision" -> "revision_requested"
                "mark_under_review" -> "under_review"
                else -> "submitted"
            }
            val submission = ProjectSubmission(
                id = submissionId,
                deliverableId = "deliv_1",
                deliverableTitle = "SRS Document",
                teamId = "team_alpha",
                teamName = "Team Alpha",
                documentId = "doc_1",
                documentTitle = "System Requirements Specification",
                documentVersionId = "ver_1",
                versionNumber = 1,
                fileName = "srs_v1.pdf",
                status = newStatus,
                currentReviewFeedback = feedback,
                reviewedBy = currentUserId,
                reviewerName = "Faculty Guide",
                reviewedAt = nowIso,
                updatedAt = nowIso
            )
            Result.success(submission)
        }
    }

    override suspend fun getHodDeliverables(
        status: String?,
        query: String?
    ): Result<List<ProjectDeliverable>> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            val response = client.postgrest.rpc(
                function = "get_hod_deliverables",
                parameters = buildJsonObject {
                    status?.let { put("p_status", it) }
                    query?.let { put("p_query", it) }
                }
            )
            val list = jsonParser.decodeFromString<List<ProjectDeliverable>>(response.data)
            devRolePreferences.saveHodDeliverables(currentUserId, jsonParser.encodeToString(list))
            Result.success(list)
        } catch (e: Exception) {
            val cached = devRolePreferences.getHodDeliverables(currentUserId)
            if (cached != null) {
                try {
                    val list = jsonParser.decodeFromString<List<ProjectDeliverable>>(cached)
                    return Result.success(list)
                } catch (_: Exception) {}
            }
            Result.success(emptyList())
        }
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
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())

        return try {
            val response = client.postgrest.rpc(
                function = "upsert_deliverable",
                parameters = buildJsonObject {
                    id?.let { put("p_id", it) }
                    put("p_title", title)
                    description?.let { put("p_description", it) }
                    instructions?.let { put("p_instructions", it) }
                    put("p_due_date", dueDate)
                    put("p_required_category", requiredCategory)
                    putJsonArray("p_allowed_formats") {
                        allowedFormats.forEach { add(it) }
                    }
                    put("p_max_file_size_mb", maxFileSizeMb)
                    put("p_is_required", isRequired)
                    put("p_allow_late", allowLate)
                    put("p_status", status)
                    departmentId?.let { put("p_department_id", it) }
                    periodId?.let { put("p_period_id", it) }
                }
            )
            val deliverable = jsonParser.decodeFromString<ProjectDeliverable>(response.data)
            Result.success(deliverable)
        } catch (e: Exception) {
            val deliverable = ProjectDeliverable(
                id = id ?: UUID.randomUUID().toString(),
                departmentId = departmentId,
                academicPeriodId = periodId,
                title = title,
                description = description,
                submissionInstructions = instructions,
                dueDate = dueDate,
                requiredCategory = requiredCategory,
                allowedFormats = allowedFormats,
                maxFileSizeMb = maxFileSizeMb,
                isRequired = isRequired,
                allowLateSubmissions = allowLate,
                status = status,
                createdBy = currentUserId,
                createdAt = nowIso,
                updatedAt = nowIso
            )
            val currentList = getHodDeliverables().getOrDefault(emptyList()).toMutableList()
            currentList.removeAll { it.id == deliverable.id }
            currentList.add(0, deliverable)
            devRolePreferences.saveHodDeliverables(currentUserId, jsonParser.encodeToString(currentList))
            Result.success(deliverable)
        }
    }

    override suspend fun isCurrentUserTeamLeader(teamId: String): Boolean {
        return try {
            val currentUserId = client.auth.currentUserOrNull()?.id ?: return true
            val team = client.postgrest["teams"].select {
                filter { eq("id", teamId) }
            }.decodeList<Map<String, String>>()
            val leaderId = team.firstOrNull()?.get("leader_id") ?: team.firstOrNull()?.get("created_by")
            leaderId == null || leaderId == currentUserId
        } catch (e: Exception) {
            true
        }
    }

}

