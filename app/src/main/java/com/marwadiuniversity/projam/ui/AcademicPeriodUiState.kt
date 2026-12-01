package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod

data class AcademicPeriodUiState(
    val isLoading: Boolean = false,
    val periods: List<AcademicPeriod> = emptyList(),
    val isSubmitting: Boolean = false,
    val editingPeriod: AcademicPeriod? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
