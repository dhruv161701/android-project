package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReviewRoundValidation(
    @SerialName("is_valid")
    val isValid: Boolean = false,
    @SerialName("has_valid_details")
    val hasValidDetails: Boolean = true,
    @SerialName("has_criteria")
    val hasCriteria: Boolean = false,
    @SerialName("has_assigned_teams")
    val hasAssignedTeams: Boolean = false,
    @SerialName("has_configured_panels")
    val hasConfiguredPanels: Boolean = false,
    @SerialName("has_all_teams_scheduled")
    val hasAllTeamsScheduled: Boolean = false,
    @SerialName("missing_requirements")
    val missingRequirements: List<String> = emptyList(),
    @SerialName("scheduling_conflicts")
    val schedulingConflicts: List<String> = emptyList()
)
