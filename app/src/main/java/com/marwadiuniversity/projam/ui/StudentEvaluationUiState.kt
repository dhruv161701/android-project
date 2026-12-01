package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.CriterionMarkItem
import com.marwadiuniversity.projam.model.EvaluationStatus
import com.marwadiuniversity.projam.model.SessionStudentItem

data class StudentEvaluationUiState(
    val isLoading: Boolean = false,
    val scheduleId: String = "",
    val teamName: String = "",
    val reviewName: String = "",
    val currentStudentIndex: Int = 0,
    val students: List<SessionStudentItem> = emptyList(),
    val criteriaMarks: List<CriterionMarkItem> = emptyList(),
    val comments: String = "",
    val totalObtainedMarks: Double = 0.0,
    val totalMaxMarks: Double = 0.0,
    val percentage: Double = 0.0,
    val isSubmitted: Boolean = false,
    val submittedAt: String? = null,
    val isGuide: Boolean = false,
    val canEvaluate: Boolean = true,
    val isSavingDraft: Boolean = false,
    val isSubmitting: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val validationError: String? = null,
    val userSuccessMessage: String? = null,
    val errorMessage: String? = null
) {
    val currentStudent: SessionStudentItem?
        get() = students.getOrNull(currentStudentIndex)

    val hasPreviousStudent: Boolean
        get() = currentStudentIndex > 0

    val hasNextStudent: Boolean
        get() = currentStudentIndex < students.lastIndex

    val isReadyToSubmit: Boolean
        get() = !isSubmitted &&
                criteriaMarks.isNotEmpty() &&
                criteriaMarks.all { it.isValid }
}
