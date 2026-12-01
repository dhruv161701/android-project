package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class ProjectDocumentVersion(
    @SerialName("id")
    val id: String = "",
    @SerialName("document_id")
    val documentId: String = "",
    @SerialName("version_number")
    val versionNumber: Int = 1,
    @SerialName("file_name")
    val fileName: String = "",
    @SerialName("file_size_bytes")
    val fileSizeBytes: Long = 0L,
    @SerialName("file_type")
    val fileType: String = "pdf",
    @SerialName("storage_path")
    val storagePath: String = "",
    @SerialName("uploaded_by")
    val uploadedBy: String? = null,
    @SerialName("uploader_name")
    val uploaderName: String? = null,
    @SerialName("changelog")
    val changelog: String? = null,
    @SerialName("created_at")
    val createdAt: String = ""
) {
    val formattedFileSize: String
        get() {
            if (fileSizeBytes < 1024) return "$fileSizeBytes B"
            val kb = fileSizeBytes / 1024.0
            if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format(Locale.US, "%.2f MB", mb)
        }
}
