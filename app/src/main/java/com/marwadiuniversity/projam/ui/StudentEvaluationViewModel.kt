package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.EvaluationRepository
import com.marwadiuniversity.projam.data.EvaluationRepositoryImpl
import com.marwadiuniversity.projam.model.CriterionMarkInput
import com.marwadiuniversity.projam.model.CriterionMarkItem
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.EvaluationStatus
import com.marwadiuniversity.projam.model.ReviewSessionDetails
import com.marwadiuniversity.projam.model.SessionStudentItem
import com.marwadiuniversity.projam.model.StudentEvaluation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class StudentEvaluationViewModel(
    private val repository: EvaluationRepository,
    private val devRolePreferences: DevRolePreferences? = null,
    private val scheduleId: String,
    private val initialStudentId: String? = null,
    private val currentFacultyId: String? = null
) : ViewModel() {

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _uiState = MutableStateFlow(StudentEvaluationUiState(isLoading = true, scheduleId = scheduleId))
    val uiState: StateFlow<StudentEvaluationUiState> = _uiState.asStateFlow()

    private var sessionDetails: ReviewSessionDetails? = null
    private val inMemoryStudentDrafts = mutableMapOf<String, Pair<List<CriterionMarkItem>, String>>()

    init {
        loadSessionAndStudent()
    }

    private fun loadSessionAndStudent() {
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            val result = repository.getReviewSessionDetails(scheduleId, currentFacultyId)
            result.onSuccess { details ->
                sessionDetails = details
                val students = details.students
                val targetIndex = if (!initialStudentId.isNullOrBlank()) {
                    val idx = students.indexOfFirst { it.studentId == initialStudentId }
                    if (idx >= 0) idx else 0
                } else 0

                val isSoleReviewer = details.panelFaculty.isEmpty() || details.panelFaculty.all { it.isSelf } || details.panelFaculty.size <= 1
                val isGuide = !isSoleReviewer && (details.isGuide || (!currentFacultyId.isNullOrBlank() && details.guideId == currentFacultyId))
                val canEvaluate = !isGuide && (details.canEvaluate || isSoleReviewer)

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    teamName = details.teamName,
                    reviewName = details.reviewName,
                    students = students,
                    currentStudentIndex = targetIndex,
                    totalMaxMarks = details.totalMaxMarks,
                    isGuide = isGuide,
                    canEvaluate = canEvaluate
                )

                loadStudentEvaluationState(targetIndex, details.criteria)
            }.onFailure { exception ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = exception.localizedMessage ?: "Failed to load review session details."
                )
            }
        }
    }

    private fun loadStudentEvaluationState(studentIndex: Int, criteria: List<EvaluationCriterion>) {
        val student = _uiState.value.students.getOrNull(studentIndex) ?: return
        val studentId = student.studentId

        // 1. Check in-memory draft first
        val inMemory = inMemoryStudentDrafts[studentId]

        // 2. Check if there is a cached draft or submitted evaluation in preferences
        var cachedEval: StudentEvaluation? = null
        if (inMemory == null) {
            val cachedDraftJson = devRolePreferences?.getCachedStudentEvaluationDraft(scheduleId, studentId)
            if (cachedDraftJson != null) {
                try {
                    cachedEval = jsonParser.decodeFromString<StudentEvaluation>(cachedDraftJson)
                } catch (_: Exception) { }
            }
        }

        val isAlreadySubmitted = student.status == EvaluationStatus.SUBMITTED || cachedEval?.isSubmitted == true
        val marksByCriterion = cachedEval?.marks?.associateBy { it.criterionId } ?: emptyMap()

        val markItems = if (inMemory != null) {
            inMemory.first
        } else {
            criteria.map { criterion ->
                val existingMark = marksByCriterion[criterion.id]
                val obtained = existingMark?.marksObtained ?: if (isAlreadySubmitted) {
                    (student.totalObtainedMarks / criteria.size)
                } else null

                CriterionMarkItem(
                    criterionId = criterion.id,
                    criterionName = criterion.name,
                    criterionDescription = criterion.description,
                    maxMarks = criterion.maxMarks,
                    marksObtained = obtained,
                    comments = existingMark?.comments
                )
            }
        }

        val obtainedTotal = if (isAlreadySubmitted && inMemory == null) {
            student.totalObtainedMarks
        } else {
            markItems.mapNotNull { it.marksObtained }.sum()
        }
        val maxTotal = criteria.sumOf { it.maxMarks }
        val pct = if (maxTotal > 0) (obtainedTotal / maxTotal) * 100.0 else 0.0

        _uiState.value = _uiState.value.copy(
            currentStudentIndex = studentIndex,
            criteriaMarks = markItems,
            comments = inMemory?.second ?: (cachedEval?.comments ?: ""),
            totalObtainedMarks = obtainedTotal,
            totalMaxMarks = maxTotal,
            percentage = pct,
            isSubmitted = isAlreadySubmitted,
            submittedAt = student.submittedAt ?: cachedEval?.submittedAt,
            hasUnsavedChanges = false,
            validationError = null
        )
    }

    fun updateMark(criterionId: String, text: String) {
        val state = _uiState.value
        if (state.isSubmitted) return // Read-only once submitted

        val trimmed = text.trim()
        val parsedValue = trimmed.toDoubleOrNull()

        val updatedItems = state.criteriaMarks.map { item ->
            if (item.criterionId == criterionId) {
                val error = when {
                    trimmed.isEmpty() -> null
                    parsedValue == null -> "Please enter a valid number"
                    parsedValue < 0.0 -> "Marks cannot be negative"
                    parsedValue > item.maxMarks -> "Cannot exceed max marks (${item.maxMarks})"
                    else -> null
                }
                item.copy(
                    marksObtained = if (error == null && parsedValue != null) parsedValue else null,
                    validationError = error
                )
            } else {
                item
            }
        }

        val obtainedSum = updatedItems.mapNotNull { it.marksObtained }.sum()
        val pct = if (state.totalMaxMarks > 0) (obtainedSum / state.totalMaxMarks) * 100.0 else 0.0

        state.currentStudent?.let {
            inMemoryStudentDrafts[it.studentId] = Pair(updatedItems, state.comments)
        }

        _uiState.value = state.copy(
            criteriaMarks = updatedItems,
            totalObtainedMarks = obtainedSum,
            percentage = pct,
            hasUnsavedChanges = true,
            validationError = null
        )
    }

    fun updateComments(comments: String) {
        val state = _uiState.value
        if (state.isSubmitted) return
        state.currentStudent?.let {
            inMemoryStudentDrafts[it.studentId] = Pair(state.criteriaMarks, comments)
        }
        _uiState.value = state.copy(
            comments = comments,
            hasUnsavedChanges = true
        )
    }

    fun saveDraft(onSaved: (() -> Unit)? = null) {
        val state = _uiState.value
        if (state.isSubmitted || state.isSavingDraft) return
        if (state.isGuide || !state.canEvaluate) {
            _uiState.value = state.copy(validationError = "Project guides attend as observers and cannot evaluate their own guided teams.")
            return
        }

        val currentStudent = state.currentStudent ?: return
        val filledMarks = state.criteriaMarks.mapNotNull { item ->
            item.marksObtained?.let { marks ->
                CriterionMarkInput(
                    criterionId = item.criterionId,
                    marksObtained = marks,
                    comments = item.comments
                )
            }
        }

        _uiState.value = state.copy(isSavingDraft = true, errorMessage = null)
        viewModelScope.launch {
            val result = repository.saveStudentEvaluationDraft(
                scheduleId = scheduleId,
                studentId = currentStudent.studentId,
                marks = filledMarks,
                comments = state.comments
            )
            result.onSuccess { eval ->
                val updatedStudents = _uiState.value.students.mapIndexed { idx, s ->
                    if (idx == _uiState.value.currentStudentIndex) {
                        s.copy(
                            evaluationStatus = "draft",
                            totalObtainedMarks = eval.totalObtainedMarks,
                            maxPossibleMarks = eval.maxPossibleMarks
                        )
                    } else s
                }
                _uiState.value = _uiState.value.copy(
                    isSavingDraft = false,
                    hasUnsavedChanges = false,
                    students = updatedStudents,
                    userSuccessMessage = "Draft saved successfully."
                )
                onSaved?.invoke()
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isSavingDraft = false,
                    errorMessage = error.localizedMessage ?: "Failed to save draft."
                )
            }
        }
    }

    fun submitEvaluation() {
        val state = _uiState.value
        if (state.isSubmitted || state.isSubmitting) return
        if (state.isGuide || !state.canEvaluate) {
            _uiState.value = state.copy(validationError = "Project guides attend as observers and cannot evaluate their own guided teams.")
            return
        }

        val currentStudent = state.currentStudent ?: return

        // Validate all criteria filled and valid
        val invalidOrEmpty = state.criteriaMarks.filter { !it.isValid }
        if (invalidOrEmpty.isNotEmpty()) {
            _uiState.value = state.copy(
                validationError = "All ${state.criteriaMarks.size} criteria must have valid marks before final submission."
            )
            return
        }

        val marksInput = state.criteriaMarks.map {
            CriterionMarkInput(
                criterionId = it.criterionId,
                marksObtained = it.marksObtained ?: 0.0,
                comments = it.comments
            )
        }

        _uiState.value = state.copy(isSubmitting = true, errorMessage = null, validationError = null)
        viewModelScope.launch {
            val result = repository.submitStudentEvaluation(
                scheduleId = scheduleId,
                studentId = currentStudent.studentId,
                marks = marksInput,
                comments = state.comments
            )
            result.onSuccess { eval ->
                val updatedStudents = _uiState.value.students.mapIndexed { idx, s ->
                    if (idx == _uiState.value.currentStudentIndex) {
                        s.copy(
                            evaluationStatus = "submitted",
                            totalObtainedMarks = eval.totalObtainedMarks,
                            maxPossibleMarks = eval.maxPossibleMarks,
                            submittedAt = eval.submittedAt
                        )
                    } else s
                }
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    isSubmitted = true,
                    submittedAt = eval.submittedAt,
                    hasUnsavedChanges = false,
                    students = updatedStudents,
                    userSuccessMessage = "Evaluation successfully submitted! It is now locked."
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = error.localizedMessage ?: "Failed to submit evaluation."
                )
            }
        }
    }

    fun selectStudentByIndex(newIndex: Int) {
        val state = _uiState.value
        if (newIndex == state.currentStudentIndex || newIndex !in state.students.indices) return

        // Auto-save draft if there are unsaved changes
        if (state.hasUnsavedChanges && !state.isSubmitted) {
            saveDraft {
                performStudentSwitch(newIndex)
            }
        } else {
            performStudentSwitch(newIndex)
        }
    }

    private fun performStudentSwitch(newIndex: Int) {
        val criteria = sessionDetails?.criteria ?: emptyList()
        loadStudentEvaluationState(newIndex, criteria)
    }

    fun nextStudent() {
        val state = _uiState.value
        if (state.hasNextStudent) {
            selectStudentByIndex(state.currentStudentIndex + 1)
        }
    }

    fun previousStudent() {
        val state = _uiState.value
        if (state.hasPreviousStudent) {
            selectStudentByIndex(state.currentStudentIndex - 1)
        }
    }

    fun dismissMessages() {
        _uiState.value = _uiState.value.copy(
            errorMessage = null,
            userSuccessMessage = null,
            validationError = null
        )
    }

    class Factory(
        private val context: Context,
        private val scheduleId: String,
        private val initialStudentId: String? = null,
        private val currentFacultyId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(StudentEvaluationViewModel::class.java)) {
                return StudentEvaluationViewModel(
                    repository = EvaluationRepositoryImpl.getInstance(context),
                    devRolePreferences = DevRolePreferences.getInstance(context),
                    scheduleId = scheduleId,
                    initialStudentId = initialStudentId,
                    currentFacultyId = currentFacultyId
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
