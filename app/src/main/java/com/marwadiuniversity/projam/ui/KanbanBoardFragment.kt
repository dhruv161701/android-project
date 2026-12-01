package com.marwadiuniversity.projam.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.RadioButton
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.DialogCreateEditTaskBinding
import com.marwadiuniversity.projam.databinding.FragmentKanbanBoardBinding
import com.marwadiuniversity.projam.model.KanbanBoardData
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import com.marwadiuniversity.projam.model.TeamMember
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class KanbanBoardFragment : Fragment() {

    private var _binding: FragmentKanbanBoardBinding? = null
    private val binding get() = _binding!!

    private val viewModel: KanbanViewModel by activityViewModels {
        KanbanViewModel.Factory(requireContext())
    }

    private lateinit var tasksAdapter: KanbanTasksAdapter
    private var currentFilter: TaskStatus? = null // null means All
    private var latestBoardData: KanbanBoardData? = null
    private var activeTeamMembers: List<TeamMember> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentKanbanBoardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val explicitTeamId = arguments?.getString(ARG_TEAM_ID)

        setupRecyclerView()
        setupListeners(explicitTeamId)
        observeState()

        if (!explicitTeamId.isNullOrBlank()) {
            viewModel.loadBoard(explicitTeamId)
        }
    }

    private fun setupRecyclerView() {
        tasksAdapter = KanbanTasksAdapter(
            onTaskClick = { task -> showCreateEditTaskDialog(task) },
            onStatusChange = { task, newStatus -> viewModel.updateTaskStatus(task.id, newStatus) }
        )
        binding.rvKanbanTasks.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = tasksAdapter
        }
    }

    private fun setupListeners(explicitTeamId: String? = null) {
        binding.btnBackKanban.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnAddTask.setOnClickListener {
            showCreateEditTaskDialog(taskToEdit = null)
        }

        binding.btnEmptyCreateTask.setOnClickListener {
            showCreateEditTaskDialog(taskToEdit = null)
        }

        binding.btnRetryKanban.setOnClickListener {
            viewModel.loadBoard(explicitTeamId)
        }

        binding.chipAll.setOnClickListener {
            currentFilter = null
            applyFilterAndSubmit()
        }
        binding.chipTodo.setOnClickListener {
            currentFilter = TaskStatus.TODO
            applyFilterAndSubmit()
        }
        binding.chipInProgress.setOnClickListener {
            currentFilter = TaskStatus.IN_PROGRESS
            applyFilterAndSubmit()
        }
        binding.chipCompleted.setOnClickListener {
            currentFilter = TaskStatus.COMPLETED
            applyFilterAndSubmit()
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        renderUiState(state)
                    }
                }
                launch {
                    viewModel.actionState.collect { actionState ->
                        handleActionState(actionState)
                    }
                }
            }
        }
    }

    private fun renderUiState(state: KanbanUiState) {
        when (state) {
            is KanbanUiState.Loading -> {
                binding.progressKanban.isVisible = true
                binding.layoutKanbanError.isVisible = false
                binding.layoutKanbanEmpty.isVisible = false
                binding.rvKanbanTasks.isVisible = false
            }
            is KanbanUiState.NoTeam -> {
                binding.progressKanban.isVisible = false
                binding.layoutKanbanError.isVisible = false
                binding.layoutKanbanEmpty.isVisible = true
                binding.rvKanbanTasks.isVisible = false
                binding.btnAddTask.isVisible = false
                binding.tvKanbanEmptyTitle.text = "No Active Team"
                binding.tvKanbanEmptyDesc.text = state.message
                binding.btnEmptyCreateTask.isVisible = false
            }
            is KanbanUiState.Error -> {
                binding.progressKanban.isVisible = false
                binding.layoutKanbanError.isVisible = true
                binding.tvKanbanError.text = state.message
                binding.layoutKanbanEmpty.isVisible = false
                binding.rvKanbanTasks.isVisible = false
            }
            is KanbanUiState.Success -> {
                binding.progressKanban.isVisible = false
                binding.layoutKanbanError.isVisible = false
                binding.btnAddTask.isVisible = true

                latestBoardData = state.board
                activeTeamMembers = state.teamMembers

                binding.tvTitleKanban.text = state.board.boardTitle
                val count = state.board.tasks.size
                binding.tvSubtitleKanban.text = "$count tasks in sprint"

                updateChipCounters(state.board)
                applyFilterAndSubmit()
            }
        }
    }

    private fun updateChipCounters(board: KanbanBoardData) {
        val total = board.tasks.size
        val todoCount = board.todoTasks.size
        val inProgCount = board.inProgressTasks.size
        val compCount = board.completedTasks.size

        binding.chipAll.text = "All ($total)"
        binding.chipTodo.text = "To Do ($todoCount)"
        binding.chipInProgress.text = "In Progress ($inProgCount)"
        binding.chipCompleted.text = "Completed ($compCount)"
    }

    private fun applyFilterAndSubmit() {
        val board = latestBoardData ?: return
        val filtered = when (currentFilter) {
            null -> board.tasks
            TaskStatus.TODO -> board.todoTasks
            TaskStatus.IN_PROGRESS -> board.inProgressTasks
            TaskStatus.COMPLETED -> board.completedTasks
        }

        tasksAdapter.submitList(filtered)

        val isEmpty = filtered.isEmpty()
        binding.layoutKanbanEmpty.isVisible = isEmpty
        binding.rvKanbanTasks.isVisible = !isEmpty

        if (isEmpty) {
            binding.tvKanbanEmptyTitle.text = when (currentFilter) {
                null -> "No Tasks Yet"
                TaskStatus.TODO -> "No Tasks in To Do"
                TaskStatus.IN_PROGRESS -> "No Tasks In Progress"
                TaskStatus.COMPLETED -> "No Completed Tasks"
            }
            binding.tvKanbanEmptyDesc.text = when (currentFilter) {
                null -> "Create tasks to organize sprints, assign work, and track project progress."
                TaskStatus.TODO -> "All caught up! Tap '+ Task' to add items for your team."
                TaskStatus.IN_PROGRESS -> "No active work right now. Start a task from To Do."
                TaskStatus.COMPLETED -> "No finished tasks yet. Complete your in-progress work!"
            }
            binding.btnEmptyCreateTask.isVisible = (currentFilter == null || currentFilter == TaskStatus.TODO)
        }
    }

    private fun handleActionState(actionState: TaskActionUiState) {
        when (actionState) {
            is TaskActionUiState.Idle -> Unit
            is TaskActionUiState.Loading -> Unit
            is TaskActionUiState.Success -> {
                Toast.makeText(requireContext(), actionState.message, Toast.LENGTH_SHORT).show()
                viewModel.resetActionState()
            }
            is TaskActionUiState.Error -> {
                Toast.makeText(requireContext(), actionState.message, Toast.LENGTH_LONG).show()
                viewModel.resetActionState()
            }
        }
    }

    private fun showCreateEditTaskDialog(taskToEdit: KanbanTask?) {
        val isEdit = taskToEdit != null
        val dialog = BottomSheetDialog(requireContext())
        val dialogBinding = DialogCreateEditTaskBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)

        dialogBinding.tvDialogTitle.text = if (isEdit) "Edit Task" else "Create Task"
        dialogBinding.btnSaveTask.text = if (isEdit) "Update Task" else "Create Task"
        dialogBinding.btnDeleteTask.isVisible = isEdit

        // Populate Assignee spinner
        val memberOptions = mutableListOf("Unassigned")
        val memberIdMap = mutableListOf<String?>()
        memberIdMap.add(null)

        activeTeamMembers.forEach { m ->
            memberOptions.add("${m.fullName} (${m.role.replaceFirstChar { it.uppercase() }})")
            memberIdMap.add(m.userId)
        }

        val spinnerAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            memberOptions
        )
        dialogBinding.spinnerTaskAssignee.adapter = spinnerAdapter

        // Pre-fill values if editing
        var selectedDueDateIso: String? = taskToEdit?.dueDate

        if (isEdit) {
            dialogBinding.etTaskTitle.setText(taskToEdit!!.title)
            dialogBinding.etTaskDescription.setText(taskToEdit.description ?: "")

            // Assignee selection
            val assigneeIndex = memberIdMap.indexOf(taskToEdit.assignedTo)
            if (assigneeIndex >= 0) {
                dialogBinding.spinnerTaskAssignee.setSelection(assigneeIndex)
            }

            // Priority
            when (taskToEdit.taskPriority) {
                TaskPriority.LOW -> dialogBinding.rbPriorityLow.isChecked = true
                TaskPriority.MEDIUM -> dialogBinding.rbPriorityMedium.isChecked = true
                TaskPriority.HIGH -> dialogBinding.rbPriorityHigh.isChecked = true
                TaskPriority.URGENT -> dialogBinding.rbPriorityUrgent.isChecked = true
            }

            // Status
            when (taskToEdit.taskStatus) {
                TaskStatus.TODO -> dialogBinding.rbStatusTodo.isChecked = true
                TaskStatus.IN_PROGRESS -> dialogBinding.rbStatusInProgress.isChecked = true
                TaskStatus.COMPLETED -> dialogBinding.rbStatusCompleted.isChecked = true
            }

            // Due Date
            updateDialogDueDateDisplay(dialogBinding, selectedDueDateIso)
        }

        // Date Picker Listener
        dialogBinding.btnPickDueDate.setOnClickListener {
            val cal = Calendar.getInstance()
            val datePickerDialog = DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    val selectedCal = Calendar.getInstance()
                    selectedCal.set(year, month, dayOfMonth, 23, 59, 59)
                    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                    selectedDueDateIso = sdf.format(selectedCal.time)
                    updateDialogDueDateDisplay(dialogBinding, selectedDueDateIso)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            datePickerDialog.show()
        }

        dialogBinding.btnClearDueDate.setOnClickListener {
            selectedDueDateIso = null
            updateDialogDueDateDisplay(dialogBinding, null)
        }

        dialogBinding.btnCloseDialog.setOnClickListener {
            dialog.dismiss()
        }

        // Delete action with confirmation
        if (isEdit) {
            dialogBinding.btnDeleteTask.setOnClickListener {
                AlertDialog.Builder(requireContext())
                    .setTitle("Delete Task")
                    .setMessage("Are you sure you want to delete \"${taskToEdit?.title}\"? This action cannot be undone.")
                    .setPositiveButton("Delete") { _, _ ->
                        viewModel.deleteTask(taskToEdit!!.id)
                        dialog.dismiss()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }

        // Save / Update action
        dialogBinding.btnSaveTask.setOnClickListener {
            val title = dialogBinding.etTaskTitle.text?.toString()?.trim() ?: ""
            if (title.isEmpty()) {
                dialogBinding.tvTaskError.isVisible = true
                dialogBinding.tvTaskError.text = "Task title is required."
                return@setOnClickListener
            }

            val desc = dialogBinding.etTaskDescription.text?.toString()?.trim()
            val selectedAssigneeIdx = dialogBinding.spinnerTaskAssignee.selectedItemPosition
            val assignedUserId = if (selectedAssigneeIdx in memberIdMap.indices) {
                memberIdMap[selectedAssigneeIdx]
            } else null

            val priority = when {
                dialogBinding.rbPriorityLow.isChecked -> TaskPriority.LOW
                dialogBinding.rbPriorityHigh.isChecked -> TaskPriority.HIGH
                dialogBinding.rbPriorityUrgent.isChecked -> TaskPriority.URGENT
                else -> TaskPriority.MEDIUM
            }

            val status = when {
                dialogBinding.rbStatusInProgress.isChecked -> TaskStatus.IN_PROGRESS
                dialogBinding.rbStatusCompleted.isChecked -> TaskStatus.COMPLETED
                else -> TaskStatus.TODO
            }

            dialogBinding.progressTaskSave.isVisible = true
            dialogBinding.btnSaveTask.isEnabled = false

            if (isEdit) {
                viewModel.updateTask(
                    taskId = taskToEdit!!.id,
                    title = title,
                    description = desc,
                    assignedTo = assignedUserId,
                    priority = priority,
                    dueDate = selectedDueDateIso,
                    status = status
                )
            } else {
                viewModel.createTask(
                    title = title,
                    description = desc,
                    assignedTo = assignedUserId,
                    priority = priority,
                    dueDate = selectedDueDateIso,
                    status = status
                )
            }

            dialog.dismiss()
        }

        dialog.show()
    }

    private fun updateDialogDueDateDisplay(
        dialogBinding: DialogCreateEditTaskBinding,
        rawIso: String?
    ) {
        if (rawIso.isNullOrBlank()) {
            dialogBinding.tvDueDateDisplay.text = "No due date set"
            dialogBinding.btnClearDueDate.isVisible = false
        } else {
            val formatted = try {
                val inputSdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                inputSdf.timeZone = TimeZone.getTimeZone("UTC")
                val cleanIso = if (rawIso.length >= 19) rawIso.substring(0, 19) else rawIso
                val date = inputSdf.parse(cleanIso)
                val outSdf = SimpleDateFormat("EEE, MMM d, yyyy", Locale.US)
                if (date != null) outSdf.format(date) else rawIso.take(10)
            } catch (_: Exception) {
                rawIso.take(10)
            }
            dialogBinding.tvDueDateDisplay.text = formatted
            dialogBinding.btnClearDueDate.isVisible = true
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_TEAM_ID = "arg_team_id"
        private const val ARG_IS_FACULTY = "arg_is_faculty"

        fun newInstance(teamId: String? = null, isFaculty: Boolean = false): KanbanBoardFragment {
            return KanbanBoardFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TEAM_ID, teamId)
                    putBoolean(ARG_IS_FACULTY, isFaculty)
                }
            }
        }
    }
}
