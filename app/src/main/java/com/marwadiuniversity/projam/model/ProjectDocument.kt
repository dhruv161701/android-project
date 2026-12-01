package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProjectDocument(
    @SerialName("id")
    val id: String = "",
    @SerialName("team_id")
    val teamId: String = "",
    @SerialName("project_id")
    val projectId: String? = null,
    @SerialName("title")
    val title: String = "",
    @SerialName("category")
    val category: String = "other",
    @SerialName("description")
    val description: String? = null,
    @SerialName("current_version_id")
    val currentVersionId: String? = null,
    @SerialName("current_version_number")
    val currentVersionNumber: Int = 1,
    @SerialName("file_name")
    val fileName: String = "",
    @SerialName("file_size_bytes")
    val fileSizeBytes: Long = 0L,
    @SerialName("file_type")
    val fileType: String = "pdf",
    @SerialName("storage_path")
    val storagePath: String = "",
    @SerialName("created_by")
    val createdBy: String? = null,
    @SerialName("creator_name")
    val creatorName: String? = null,
    @SerialName("created_at")
    val createdAt: String = "",
    @SerialName("updated_at")
    val updatedAt: String? = null,
    @SerialName("versions")
    val versions: List<ProjectDocumentVersion> = emptyList()
) {
    val categoryEnum: DocumentCategory
        get() = DocumentCategory.fromTechnicalName(category)

    val formattedFileSize: String
        get() {
            if (fileSizeBytes < 1024) return "$fileSizeBytes B"
            val kb = fileSizeBytes / 1024.0
            if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format(java.util.Locale.US, "%.2f MB", mb)
        }
}
