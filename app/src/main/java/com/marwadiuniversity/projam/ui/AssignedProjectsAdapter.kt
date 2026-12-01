package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemAssignedProjectCardBinding
import com.marwadiuniversity.projam.model.AssignedProject

class AssignedProjectsAdapter(
    private val onProjectClicked: (AssignedProject) -> Unit
) : ListAdapter<AssignedProject, AssignedProjectsAdapter.ProjectViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProjectViewHolder {
        val binding = ItemAssignedProjectCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ProjectViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ProjectViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ProjectViewHolder(
        private val binding: ItemAssignedProjectCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(project: AssignedProject) {
            val context = binding.root.context

            binding.tvCardTeamName.text = project.teamName
            binding.tvCardProjectTitle.text = project.title
            binding.tvCardLeaderName.text = "Leader: ${project.leaderName}"
            binding.tvCardMemberCount.text = "${project.memberCount} ${if (project.memberCount == 1) "member" else "members"}"

            binding.tvCardStatusBadge.text = project.statusFormatted
            when (project.status.lowercase()) {
                "completed" -> {
                    binding.tvCardStatusBadge.setBackgroundResource(R.drawable.bg_banner_success)
                    binding.tvCardStatusBadge.setTextColor(context.getColor(R.color.secondary_deep_olive))
                }
                "approved", "in_progress" -> {
                    binding.tvCardStatusBadge.setBackgroundResource(R.drawable.bg_banner_warning)
                    binding.tvCardStatusBadge.setTextColor(context.getColor(R.color.primary_warm_saffron))
                }
                else -> {
                    binding.tvCardStatusBadge.setBackgroundResource(R.drawable.bg_banner_warning)
                    binding.tvCardStatusBadge.setTextColor(context.getColor(R.color.secondary_text))
                }
            }

            // Task Progress Summary
            binding.tvCardTaskSummary.text = project.taskSummaryFormatted
            binding.progressCardTask.progress = project.completionPercentage

            // Last Activity
            binding.tvCardLastActivity.text = project.formattedLastActivity

            // Avatar
            if (!project.leaderAvatarUrl.isNullOrBlank()) {
                binding.ivCardLeaderAvatar.load(project.leaderAvatarUrl) {
                    crossfade(true)
                    transformations(CircleCropTransformation())
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                }
            } else {
                binding.ivCardLeaderAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }

            binding.root.setOnClickListener {
                onProjectClicked(project)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<AssignedProject>() {
        override fun areItemsTheSame(oldItem: AssignedProject, newItem: AssignedProject): Boolean {
            return oldItem.projectId == newItem.projectId
        }

        override fun areContentsTheSame(oldItem: AssignedProject, newItem: AssignedProject): Boolean {
            return oldItem == newItem
        }
    }
}
