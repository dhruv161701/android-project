package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AnnouncementItem(
    val id: String,
    val title: String,
    val message: String,
    val category: String = "general",
    @SerialName("target_audience")
    val targetAudience: String = "all",
    @SerialName("department_id")
    val departmentId: String? = null,
    @SerialName("department_name")
    val departmentName: String? = null,
    @SerialName("academic_period_id")
    val academicPeriodId: String? = null,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null,
    val status: String = "draft",
    @SerialName("created_by")
    val createdBy: String = "",
    @SerialName("author_name")
    val authorName: String? = null,
    @SerialName("created_at")
    val createdAt: String = "",
    @SerialName("published_at")
    val publishedAt: String? = null,
    @SerialName("expires_at")
    val expiresAt: String? = null,
    @SerialName("attachment_url")
    val attachmentUrl: String? = null,
    @SerialName("attachment_name")
    val attachmentName: String? = null,
    @SerialName("is_read")
    val isRead: Boolean = false
) {
    val isDraft: Boolean get() = status.equals("draft", ignoreCase = true)
    val isPublished: Boolean get() = status.equals("published", ignoreCase = true)
    val isArchived: Boolean get() = status.equals("archived", ignoreCase = true)

    val formattedAudience: String
        get() = when (targetAudience.lowercase()) {
            "all" -> "All Users"
            "students" -> "Students Only"
            "guides" -> "Guides & Faculty"
            "reviewers" -> "Review Panel Faculty"
            "department" -> departmentName ?: "Department Users"
            "period" -> academicPeriodName ?: "Academic Period"
            else -> targetAudience.replaceFirstChar { it.uppercase() }
        }

    val formattedCategory: String
        get() = when (category.lowercase()) {
            "general" -> "General"
            "academic" -> "Academic"
            "review" -> "Review Round"
            "submission" -> "Submission"
            "urgent" -> "Urgent Alert"
            else -> category.replaceFirstChar { it.uppercase() }
        }
}
