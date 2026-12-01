package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.KanbanRepository
import com.marwadiuniversity.projam.data.KanbanRepositoryImpl
import com.marwadiuniversity.projam.data.StudentRepository
import com.marwadiuniversity.projam.data.StudentRepositoryImpl
import com.marwadiuniversity.projam.model.KanbanBoardData
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import com.marwadiuniversity.projam.model.TeamMember
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class KanbanViewModel(
    private val kanbanRepository: KanbanRepository,
    private val studentRepository: StudentRepository,
    private val authRepository: AuthRepository,
    private val devRolePreferences: DevRolePreferences? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<KanbanUiState>(KanbanUiState.Loading)
    val uiState: StateFlow<KanbanUiState> = _uiState.asStateFlow()

    private val _actionState = MutableStateFlow<TaskActionUiState>(TaskActionUiState.Idle)
    val actionState: StateFlow<TaskActionUiState> = _actionState.asStateFlow()

    private var currentTeamId: String? = null
    private var cachedTeamMembers: List<TeamMember> = emptyList()
    private var isLeader: Boolean = false
    private var realtimeJob: Job? = null

    init {
        loadBoard()
    }

    fun loadBoard(explicitTeamId: String? = null) {
        viewModelScope.launch {
            _uiState.value = KanbanUiState.Loading

            val teamId = explicitTeamId ?: run {
                val teamRes = studentRepository.getMyTeamDetails()
                val details = teamRes.getOrNull()
                if (details == null) {
                    _uiState.value = KanbanUiState.NoTeam()
                    return@launch
                }
                cachedTeamMembers = details.members
                isLeader = details.isLeader
                details.team.id
            }

            val membersRes = kanbanRepository.getTeamMembers(teamId)
            val fetchedMembers = membersRes.getOrNull()
            if (!fetchedMembers.isNullOrEmpty()) {
                cachedTeamMembers = fetchedMembers
            }

            if (explicitTeamId != null) {
                isLeader = true
            }

            currentTeamId = teamId

            val boardRes = kanbanRepository.getKanbanBoard(teamId)
            boardRes.onSuccess { boardData ->
                _uiState.value = KanbanUiState.Success(
                    board = boardData,
                    teamMembers = cachedTeamMembers,
                    isLeader = isLeader
                )
                subscribeToRealtimeUpdates(teamId)
            }.onFailure { error ->
                _uiState.value = KanbanUiState.Error(error.message ?: "Failed to load Kanban board.")
            }
        }
    }

    private fun subscribeToRealtimeUpdates(teamId: String) {
        realtimeJob?.cancel()
        realtimeJob = viewModelScope.launch {
            launch {
                kanbanRepository.observeTaskChanges(teamId)
                    .catch { /* ignore stream errors */ }
                    .collect { task ->
                        handleRealtimeTaskChange(task)
                    }
            }
            launch {
                kanbanRepository.observeBoardUpdates()
                    .catch { /* ignore stream errors */ }
                    .collect {
                        refreshBoardSilently(teamId)
                    }
            }
        }
    }

    private fun handleRealtimeTaskChange(task: KanbanTask) {
        val currentState = _uiState.value
        if (currentState is KanbanUiState.Success) {
            val existingTasks = currentState.board.tasks.toMutableList()
            val index = existingTasks.indexOfFirst { it.id == task.id }
            if (index >= 0) {
                existingTasks[index] = task
            } else {
                existingTasks.add(0, task)
            }
            val updatedBoard = currentState.board.copy(tasks = existingTasks)
            _uiState.value = currentState.copy(board = updatedBoard)
        }
    }

    private fun refreshBoardSilently(teamId: String) {
        viewModelScope.launch {
            val boardRes = kanbanRepository.getKanbanBoard(teamId)
            boardRes.onSuccess { boardData ->
                val currentState = _uiState.value
                if (currentState is KanbanUiState.Success) {
                    _uiState.value = currentState.copy(board = boardData)
                }
            }
        }
    }

    fun createTask(
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ) {
        val teamId = currentTeamId ?: return
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            _actionState.value = TaskActionUiState.Error("Task title cannot be empty.")
            return
        }

        viewModelScope.launch {
            _actionState.value = TaskActionUiState.Loading
            val result = kanbanRepository.createKanbanTask(
                teamId = teamId,
                title = trimmed,
                description = description,
                assignedTo = assignedTo,
                priority = priority,
                dueDate = dueDate,
                status = status
            )
            result.onSuccess { createdTask ->
                _actionState.value = TaskActionUiState.Success(createdTask, "Task created successfully")
                refreshBoardSilently(teamId)
            }.onFailure { err ->
                _actionState.value = TaskActionUiState.Error(err.message ?: "Failed to create task.")
            }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ) {
        val teamId = currentTeamId ?: return
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            _actionState.value = TaskActionUiState.Error("Task title cannot be empty.")
            return
        }

        viewModelScope.launch {
            _actionState.value = TaskActionUiState.Loading
            val result = kanbanRepository.updateKanbanTask(
                taskId = taskId,
                teamId = teamId,
                title = trimmed,
                description = description,
                assignedTo = assignedTo,
                priority = priority,
                dueDate = dueDate,
                status = status
            )
            result.onSuccess { updatedTask ->
                _actionState.value = TaskActionUiState.Success(updatedTask, "Task updated successfully")
                refreshBoardSilently(teamId)
            }.onFailure { err ->
                _actionState.value = TaskActionUiState.Error(err.message ?: "Failed to update task.")
            }
        }
    }

    fun updateTaskStatus(taskId: String, newStatus: TaskStatus) {
        val teamId = currentTeamId ?: return
        viewModelScope.launch {
            // Optimistic update
            val currentState = _uiState.value
            if (currentState is KanbanUiState.Success) {
                val updatedTasks = currentState.board.tasks.map { task ->
                    if (task.id == taskId) task.copy(status = newStatus.technicalName) else task
                }
                _uiState.value = currentState.copy(board = currentState.board.copy(tasks = updatedTasks))
            }

            val result = kanbanRepository.updateTaskStatus(taskId, teamId, newStatus)
            result.onFailure {
                // Revert on failure
                refreshBoardSilently(teamId)
                _actionState.value = TaskActionUiState.Error("Failed to move task: ${it.message}")
            }
        }
    }

    fun deleteTask(taskId: String) {
        val teamId = currentTeamId ?: return
        viewModelScope.launch {
            _actionState.value = TaskActionUiState.Loading

            // Optimistic removal
            val currentState = _uiState.value
            if (currentState is KanbanUiState.Success) {
                val updatedTasks = currentState.board.tasks.filterNot { it.id == taskId }
                _uiState.value = currentState.copy(board = currentState.board.copy(tasks = updatedTasks))
            }

            val result = kanbanRepository.deleteTask(taskId, teamId)
            result.onSuccess {
                _actionState.value = TaskActionUiState.Success(null, "Task deleted successfully")
            }.onFailure { err ->
                refreshBoardSilently(teamId)
                _actionState.value = TaskActionUiState.Error(err.message ?: "Failed to delete task.")
            }
        }
    }

    fun resetActionState() {
        _actionState.value = TaskActionUiState.Idle
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val authRepo = AuthRepositoryImpl(devRolePreferences = devPrefs)
            val studentRepo = StudentRepositoryImpl(devRolePreferences = devPrefs)
            val kanbanRepo = KanbanRepositoryImpl(devRolePreferences = devPrefs)
            return KanbanViewModel(
                kanbanRepository = kanbanRepo,
                studentRepository = studentRepo,
                authRepository = authRepo,
                devRolePreferences = devPrefs
            ) as T
        }
    }
}
