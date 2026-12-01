package com.marwadiuniversity.projam.ui

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemKanbanTaskBinding
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class KanbanTasksAdapter(
    private val onTaskClick: (KanbanTask) -> Unit,
    private val onStatusChange: (KanbanTask, TaskStatus) -> Unit
) : ListAdapter<KanbanTask, KanbanTasksAdapter.TaskViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val binding = ItemKanbanTaskBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TaskViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TaskViewHolder(
        private val binding: ItemKanbanTaskBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(task: KanbanTask) {
            val context = itemView.context

            binding.tvTaskTitle.text = task.title

            val hasDesc = !task.description.isNullOrBlank() && task.description != "null"
            binding.tvTaskDescription.isVisible = hasDesc
            binding.tvTaskDescription.text = task.description

            // Priority badge styling
            binding.tvTaskPriorityBadge.text = task.taskPriority.displayName
            applyPriorityStyle(context, task.taskPriority)

            // Status badge
            binding.tvTaskStatusBadge.text = task.taskStatus.displayName

            // Assignee
            val hasAssignee = !task.assigneeName.isNullOrBlank() && task.assigneeName != "null"
            binding.tvTaskAssigneeName.text = if (hasAssignee) task.assigneeName else "Unassigned"
            if (!task.assigneeAvatarUrl.isNullOrBlank() && task.assigneeAvatarUrl != "null") {
                binding.ivTaskAssigneeAvatar.load(task.assigneeAvatarUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                    transformations(CircleCropTransformation())
                }
            } else {
                binding.ivTaskAssigneeAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }

            // Due Date
            val hasDueDate = !task.dueDate.isNullOrBlank() && task.dueDate != "null"
            val formattedDate = if (hasDueDate) formatDueDate(task.dueDate) else null
            binding.tvTaskDueDate.text = formattedDate ?: "No deadline"

            // Quick status buttons
            when (task.taskStatus) {
                TaskStatus.TODO -> {
                    binding.btnMovePrev.isVisible = false
                    binding.btnMoveNext.isVisible = true
                    binding.btnMoveNext.text = "Start →"
                    binding.btnMoveNext.setOnClickListener {
                        onStatusChange(task, TaskStatus.IN_PROGRESS)
                    }
                }
                TaskStatus.IN_PROGRESS -> {
                    binding.btnMovePrev.isVisible = true
                    binding.btnMovePrev.text = "← To Do"
                    binding.btnMovePrev.setOnClickListener {
                        onStatusChange(task, TaskStatus.TODO)
                    }
                    binding.btnMoveNext.isVisible = true
                    binding.btnMoveNext.text = "Done ✓"
                    binding.btnMoveNext.setOnClickListener {
                        onStatusChange(task, TaskStatus.COMPLETED)
                    }
                }
                TaskStatus.COMPLETED -> {
                    binding.btnMovePrev.isVisible = true
                    binding.btnMovePrev.text = "← Reopen"
                    binding.btnMovePrev.setOnClickListener {
                        onStatusChange(task, TaskStatus.IN_PROGRESS)
                    }
                    binding.btnMoveNext.isVisible = false
                }
            }

            binding.cardTaskRoot.setOnClickListener {
                onTaskClick(task)
            }
        }

        private fun applyPriorityStyle(context: Context, priority: TaskPriority) {
            val colorRes = when (priority) {
                TaskPriority.LOW -> R.color.secondary_deep_olive
                TaskPriority.MEDIUM -> R.color.primary_warm_saffron
                TaskPriority.HIGH -> R.color.tertiary_terracotta
                TaskPriority.URGENT -> R.color.error
            }
            val color = ContextCompat.getColor(context, colorRes)
            binding.tvTaskPriorityBadge.setTextColor(color)
        }

        private fun formatDueDate(rawIso: String?): String? {
            if (rawIso.isNullOrBlank()) return null
            return try {
                val inputSdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                inputSdf.timeZone = TimeZone.getTimeZone("UTC")
                val cleanIso = if (rawIso.length >= 19) rawIso.substring(0, 19) else rawIso
                val date = inputSdf.parse(cleanIso) ?: return rawIso.take(10)
                val outSdf = SimpleDateFormat("MMM d, yyyy", Locale.US)
                outSdf.format(date)
            } catch (_: Exception) {
                rawIso.take(10)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<KanbanTask>() {
        override fun areItemsTheSame(oldItem: KanbanTask, newItem: KanbanTask): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: KanbanTask, newItem: KanbanTask): Boolean {
            return oldItem == newItem
        }
    }
}
