package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SessionStudentItem(
    @SerialName("student_id")
    val studentId: String,
    @SerialName("student_name")
    val studentName: String,
    @SerialName("student_email")
    val studentEmail: String? = null,
    @SerialName("avatar_url")
    val avatarUrl: String? = null,
    @SerialName("is_leader")
    val isLeader: Boolean = false,
    @SerialName("evaluation_status")
    val evaluationStatus: String = "not_started",
    @SerialName("total_obtained_marks")
    val totalObtainedMarks: Double = 0.0,
    @SerialName("max_possible_marks")
    val maxPossibleMarks: Double = 0.0,
    @SerialName("submitted_at")
    val submittedAt: String? = null
) {
    val status: EvaluationStatus
        get() = EvaluationStatus.fromTechnicalName(evaluationStatus)
}
