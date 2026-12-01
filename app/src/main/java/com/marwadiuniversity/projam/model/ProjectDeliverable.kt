package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProjectDeliverable(
    @SerialName("id")
    val id: String = "",
    @SerialName("department_id")
    val departmentId: String? = null,
    @SerialName("department_name")
    val departmentName: String? = null,
    @SerialName("academic_period_id")
    val academicPeriodId: String? = null,
    @SerialName("academic_period_name")
    val academicPeriodName: String? = null,
    @SerialName("title")
    val title: String = "",
    @SerialName("description")
    val description: String? = null,
    @SerialName("submission_instructions")
    val submissionInstructions: String? = null,
    @SerialName("due_date")
    val dueDate: String = "",
    @SerialName("required_category")
    val requiredCategory: String = "project_report",
    @SerialName("allowed_formats")
    val allowedFormats: List<String> = listOf("pdf", "docx", "pptx", "zip"),
    @SerialName("max_file_size_mb")
    val maxFileSizeMb: Int = 25,
    @SerialName("is_required")
    val isRequired: Boolean = true,
    @SerialName("allow_late_submissions")
    val allowLateSubmissions: Boolean = true,
    @SerialName("status")
    val status: String = "published", // draft, published, archived
    @SerialName("created_by")
    val createdBy: String? = null,
    @SerialName("created_at")
    val createdAt: String = "",
    @SerialName("updated_at")
    val updatedAt: String? = null,
    // Joined submission fields for current team when queried in student context:
    @SerialName("submission")
    val submission: ProjectSubmission? = null
) {
    val categoryEnum: DocumentCategory
        get() = DocumentCategory.fromTechnicalName(requiredCategory)

    val currentSubmissionStatus: DeliverableSubmissionStatus
        get() = when {
            submission == null -> DeliverableSubmissionStatus.NOT_SUBMITTED
            submission.isLate && submission.status == "submitted" -> DeliverableSubmissionStatus.LATE
            else -> DeliverableSubmissionStatus.fromTechnicalName(submission.status)
        }
}
