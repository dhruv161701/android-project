package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.EligibleReviewTeam
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.HodFacultyGuideDistribution
import com.marwadiuniversity.projam.model.ReviewPanel
import com.marwadiuniversity.projam.model.ReviewRound
import com.marwadiuniversity.projam.model.ReviewRoundValidation
import com.marwadiuniversity.projam.model.ReviewTeamSchedule

data class ReviewDetailsUiState(
    val isLoading: Boolean = false,
    val reviewRound: ReviewRound? = null,
    val activeTab: Int = 0, // 0 = Criteria, 1 = Teams & Schedule, 2 = Panels
    val criteria: List<EvaluationCriterion> = emptyList(),
    val totalMaxMarks: Double = 0.0,
    val eligibleTeams: List<EligibleReviewTeam> = emptyList(),
    val schedules: List<ReviewTeamSchedule> = emptyList(),
    val panels: List<ReviewPanel> = emptyList(),
    val availableFaculty: List<HodFacultyGuideDistribution> = emptyList(),
    val validation: ReviewRoundValidation? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val isDraft: Boolean
        get() = reviewRound?.isEditable == true

    val isPublished: Boolean
        get() = reviewRound?.isPublished == true
}
