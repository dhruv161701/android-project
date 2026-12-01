package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.HodRepositoryImpl
import com.marwadiuniversity.projam.data.ReviewRepository
import com.marwadiuniversity.projam.data.ReviewRepositoryImpl
import com.marwadiuniversity.projam.model.ReviewRoundValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReviewDetailsViewModel(
    val reviewRoundId: String,
    private val reviewRepository: ReviewRepository,
    private val hodRepository: HodRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewDetailsUiState(isLoading = true))
    val uiState: StateFlow<ReviewDetailsUiState> = _uiState.asStateFlow()

    init {
        loadAll()
        observeRealtime()
    }

    private fun observeRealtime() {
        reviewRepository.observeReviewRealtime()
            .onEach {
                loadAll(silent = true)
            }
            .catch { }
            .launchIn(viewModelScope)
    }

    fun switchTab(tabIndex: Int) {
        _uiState.update { it.copy(activeTab = tabIndex) }
    }

    fun loadAll(silent: Boolean = false) {
        if (!silent) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        }

        viewModelScope.launch {
            // Load review round info
            val roundsResult = reviewRepository.getReviewRounds()
            val round = roundsResult.getOrDefault(emptyList()).firstOrNull { it.id == reviewRoundId }

            // Load criteria
            val criteriaResult = reviewRepository.getEvaluationCriteria(reviewRoundId)
            val criteria = criteriaResult.getOrDefault(emptyList())
            val totalMarks = criteria.sumOf { it.maxMarks }

            // Load schedules & eligible teams
            val schedulesResult = reviewRepository.getReviewTeamSchedules(reviewRoundId)
            val schedules = schedulesResult.getOrDefault(emptyList())

            val teamsResult = reviewRepository.getEligibleTeamsForReview(reviewRoundId)
            val eligibleTeams = teamsResult.getOrDefault(emptyList())

            // Load panels & available faculty
            val panelsResult = reviewRepository.getReviewPanels(reviewRoundId)
            val panels = panelsResult.getOrDefault(emptyList())

            val facultyResult = hodRepository.getFacultyDirectory()
            val faculty = facultyResult.getOrDefault(emptyList()).filter { it.isEligible }

            // Validation check
            val validationResult = reviewRepository.validateReviewRound(reviewRoundId)
            val validation = validationResult.getOrNull()

            _uiState.update {
                it.copy(
                    isLoading = false,
                    reviewRound = round ?: it.reviewRound,
                    criteria = criteria,
                    totalMaxMarks = totalMarks,
                    schedules = schedules,
                    eligibleTeams = eligibleTeams,
                    panels = panels,
                    availableFaculty = faculty,
                    validation = validation,
                    errorMessage = if (criteriaResult.isFailure) criteriaResult.exceptionOrNull()?.message else null
                )
            }
        }
    }

    // ------------------------------------------------------------------------
    // Criteria Operations
    // ------------------------------------------------------------------------
    fun addOrEditCriterion(
        id: String? = null,
        name: String,
        description: String?,
        maxMarks: Double,
        displayOrder: Int = 1,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.upsertEvaluationCriterion(
                id = id,
                reviewRoundId = reviewRoundId,
                name = name,
                description = description,
                maxMarks = maxMarks,
                displayOrder = displayOrder
            )
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        successMessage = if (id == null) "Criterion added." else "Criterion updated."
                    )
                }
                loadAll(silent = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to save criterion."
                    )
                }
            }
        }
    }

    fun deleteCriterion(criterionId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.deleteEvaluationCriterion(criterionId, reviewRoundId)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false, successMessage = "Criterion deleted.") }
                loadAll(silent = true)
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to delete criterion."
                    )
                }
            }
        }
    }

    fun reorderCriteria(orderedIds: List<String>) {
        viewModelScope.launch {
            reviewRepository.reorderEvaluationCriteria(reviewRoundId, orderedIds)
            loadAll(silent = true)
        }
    }

    // ------------------------------------------------------------------------
    // Team & Scheduling Operations
    // ------------------------------------------------------------------------
    fun scheduleTeam(
        id: String? = null,
        teamId: String,
        panelId: String?,
        scheduledDate: String,
        startTime: String,
        endTime: String,
        location: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.scheduleReviewTeam(
                id = id,
                reviewRoundId = reviewRoundId,
                teamId = teamId,
                panelId = panelId,
                scheduledDate = scheduledDate,
                startTime = startTime,
                endTime = endTime,
                location = location
            )
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        successMessage = "Team review scheduled successfully."
                    )
                }
                loadAll(silent = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Scheduling conflict or error."
                    )
                }
            }
        }
    }

    fun removeTeamFromReview(teamId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.removeTeamFromReview(reviewRoundId, teamId)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false, successMessage = "Team removed from review.") }
                loadAll(silent = true)
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to remove team."
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------------
    // Review Panel Operations
    // ------------------------------------------------------------------------
    fun createOrEditPanel(
        id: String? = null,
        name: String,
        description: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.upsertReviewPanel(
                id = id,
                reviewRoundId = reviewRoundId,
                name = name,
                description = description
            )
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        successMessage = if (id == null) "Panel created." else "Panel updated."
                    )
                }
                loadAll(silent = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to save panel."
                    )
                }
            }
        }
    }

    fun deletePanel(panelId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.deleteReviewPanel(panelId)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false, successMessage = "Panel deleted.") }
                loadAll(silent = true)
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to delete panel."
                    )
                }
            }
        }
    }

    fun assignFacultyToPanel(
        panelId: String,
        facultyId: String,
        role: String = "reviewer",
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.assignFacultyToPanel(panelId, facultyId, role)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        successMessage = "Faculty assigned to panel."
                    )
                }
                loadAll(silent = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to assign faculty."
                    )
                }
            }
        }
    }

    fun removeFacultyFromPanel(panelId: String, facultyId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.removeFacultyFromPanel(panelId, facultyId)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false, successMessage = "Faculty removed from panel.") }
                loadAll(silent = true)
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to remove faculty."
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------------
    // Validation & Publish Operations
    // ------------------------------------------------------------------------
    fun validateReview(onResult: (ReviewRoundValidation) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.validateReviewRound(reviewRoundId)
            val validation = result.getOrNull()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    validation = validation
                )
            }
            if (validation != null) {
                onResult(validation)
            }
        }
    }

    fun publishReview(onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = reviewRepository.publishReviewRound(reviewRoundId)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        reviewRound = result.getOrNull(),
                        successMessage = "Review round published successfully!"
                    )
                }
                loadAll(silent = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to publish review round."
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    class Factory(
        private val context: Context,
        private val reviewRoundId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val reviewRepo = ReviewRepositoryImpl(devRolePreferences = devPrefs)
            val hodRepo = HodRepositoryImpl(devRolePreferences = devPrefs)
            return ReviewDetailsViewModel(reviewRoundId, reviewRepo, hodRepo) as T
        }
    }
}
