package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.KanbanBoardData
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.TeamMember

sealed interface KanbanUiState {
    data object Loading : KanbanUiState

    data class NoTeam(
        val message: String = "You must belong to an active team to access the Kanban board."
    ) : KanbanUiState

    data class Success(
        val board: KanbanBoardData,
        val teamMembers: List<TeamMember>,
        val isLeader: Boolean = false
    ) : KanbanUiState

    data class Error(val message: String) : KanbanUiState
}

sealed interface TaskActionUiState {
    data object Idle : TaskActionUiState
    data object Loading : TaskActionUiState
    data class Success(val task: KanbanTask?, val message: String) : TaskActionUiState
    data class Error(val message: String) : TaskActionUiState
}
