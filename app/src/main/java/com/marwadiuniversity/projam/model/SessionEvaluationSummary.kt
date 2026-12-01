package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StudentSummaryItem(
    @SerialName("student_id")
    val studentId: String,
    @SerialName("student_name")
    val studentName: String,
    @SerialName("student_email")
    val studentEmail: String? = null,
    val status: String = "not_started",
    @SerialName("total_obtained_marks")
    val totalObtainedMarks: Double? = null,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    @SerialName("submitted_at")
    val submittedAt: String? = null
) {
    val evaluationStatus: EvaluationStatus
        get() = EvaluationStatus.fromTechnicalName(status)

    val percentage: Double
        get() = if (maxPossibleMarks > 0 && totalObtainedMarks != null) {
            (totalObtainedMarks / maxPossibleMarks) * 100.0
        } else 0.0
}

@Serializable
data class SessionEvaluationSummary(
    @SerialName("schedule_id")
    val scheduleId: String,
    @SerialName("total_students_assigned")
    val totalStudentsAssigned: Int = 0,
    @SerialName("students_submitted")
    val studentsSubmitted: Int = 0,
    @SerialName("students_draft")
    val studentsDraft: Int = 0,
    @SerialName("students_awaiting")
    val studentsAwaiting: Int = 0,
    val students: List<StudentSummaryItem> = emptyList()
) {
    val progressPercentage: Int
        get() = if (totalStudentsAssigned > 0) {
            ((studentsSubmitted.toDouble() / totalStudentsAssigned.toDouble()) * 100).toInt()
        } else 0
}
