package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.HodDashboardOverview
import com.marwadiuniversity.projam.model.UserProfile

data class HodDashboardUiState(
    val isLoading: Boolean = false,
    val hodProfile: UserProfile? = null,
    val overview: HodDashboardOverview = HodDashboardOverview(),
    val errorMessage: String? = null
)
