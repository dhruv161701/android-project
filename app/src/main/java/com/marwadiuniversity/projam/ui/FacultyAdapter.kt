package com.marwadiuniversity.projam.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemFacultyCardBinding
import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.TeamGuideStatus

class FacultyAdapter(
    private val onRequestClicked: (FacultyMember) -> Unit,
    private val onFacultyClicked: (FacultyMember) -> Unit
) : ListAdapter<FacultyMember, FacultyAdapter.FacultyViewHolder>(FacultyDiffCallback()) {

    var teamGuideStatus: TeamGuideStatus? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FacultyViewHolder {
        val binding = ItemFacultyCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return FacultyViewHolder(binding)
    }

    override fun onBindViewHolder(holder: FacultyViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class FacultyViewHolder(
        private val binding: ItemFacultyCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(faculty: FacultyMember) {
            val context = binding.root.context

            binding.tvFacultyName.text = faculty.fullName
            binding.tvFacultyDept.text = "${faculty.designation} • ${faculty.department}"

            if (!faculty.cabinLocation.isNullOrBlank()) {
                binding.tvFacultyCabin.text = faculty.cabinLocation
                binding.tvFacultyCabin.visibility = View.VISIBLE
            } else {
                binding.tvFacultyCabin.visibility = View.GONE
            }

            val maxStr = faculty.maxTeams?.toString() ?: "No limit"
            binding.tvFacultyQuota.text = "Guiding: ${faculty.activeTeamsCount}/$maxStr Teams"

            // Load avatar
            if (!faculty.avatarUrl.isNullOrBlank()) {
                binding.ivFacultyAvatar.load(faculty.avatarUrl) {
                    crossfade(true)
                    transformations(CircleCropTransformation())
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                }
            } else {
                binding.ivFacultyAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }

            // Determine Request Button state based on teamGuideStatus
            val status = teamGuideStatus
            val isAssigned = status?.hasAssignedGuide == true
            val isAssignedToThis = status?.assignedGuide?.id == faculty.id
            val isPending = status?.hasPendingRequest == true
            val isRequestedToThis = status?.activeRequest?.facultyId == faculty.id && status.activeRequest.isPending
            val isLeader = status?.isLeader ?: true
            val isAtCap = faculty.isAtCapacity

            when {
                isAssignedToThis -> {
                    binding.btnRequestFaculty.isEnabled = false
                    binding.btnRequestFaculty.text = "Assigned Guide"
                    binding.btnRequestFaculty.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.secondary_deep_olive)
                    )
                    binding.tvFacultyStatusNotice.visibility = View.GONE
                }
                isAssigned -> {
                    binding.btnRequestFaculty.isEnabled = false
                    binding.btnRequestFaculty.text = "Guide Assigned"
                    binding.btnRequestFaculty.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.card_border)
                    )
                    binding.tvFacultyStatusNotice.visibility = View.GONE
                }
                isRequestedToThis -> {
                    binding.btnRequestFaculty.isEnabled = false
                    binding.btnRequestFaculty.text = "Pending"
                    binding.btnRequestFaculty.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.warning)
                    )
                    binding.tvFacultyStatusNotice.visibility = View.GONE
                }
                isPending -> {
                    binding.btnRequestFaculty.isEnabled = false
                    binding.btnRequestFaculty.text = "Request Pending"
                    binding.btnRequestFaculty.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.card_border)
                    )
                    binding.tvFacultyStatusNotice.visibility = View.GONE
                }
                !isLeader -> {
                    binding.btnRequestFaculty.isEnabled = false
                    binding.btnRequestFaculty.text = "Leader Only"
                    binding.btnRequestFaculty.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.card_border)
                    )
                    binding.tvFacultyStatusNotice.visibility = View.GONE
                }
                isAtCap -> {
                    binding.btnRequestFaculty.isEnabled = false
                    binding.btnRequestFaculty.text = "Capacity Full"
                    binding.btnRequestFaculty.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.card_border)
                    )
                    binding.tvFacultyStatusNotice.text = "At full team guidance quota"
                    binding.tvFacultyStatusNotice.visibility = View.VISIBLE
                }
                else -> {
                    binding.btnRequestFaculty.isEnabled = true
                    binding.btnRequestFaculty.text = "Request Guide"
                    binding.btnRequestFaculty.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.primary_warm_saffron)
                    )
                    binding.tvFacultyStatusNotice.visibility = View.GONE
                }
            }

            binding.btnRequestFaculty.setOnClickListener {
                if (binding.btnRequestFaculty.isEnabled) {
                    onRequestClicked(faculty)
                }
            }

            binding.root.setOnClickListener {
                onFacultyClicked(faculty)
            }
        }
    }

    private class FacultyDiffCallback : DiffUtil.ItemCallback<FacultyMember>() {
        override fun areItemsTheSame(oldItem: FacultyMember, newItem: FacultyMember): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: FacultyMember, newItem: FacultyMember): Boolean {
            return oldItem == newItem
        }
    }
}
