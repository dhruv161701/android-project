package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemMeetingRecordBinding
import com.marwadiuniversity.projam.model.MeetingRecord

class MeetingRecordsAdapter(
    var isFacultyGuide: Boolean = false,
    private val onEditClicked: (MeetingRecord) -> Unit,
    private val onDeleteClicked: (MeetingRecord) -> Unit
) : ListAdapter<MeetingRecord, MeetingRecordsAdapter.MeetingViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MeetingViewHolder {
        val binding = ItemMeetingRecordBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return MeetingViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MeetingViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class MeetingViewHolder(
        private val binding: ItemMeetingRecordBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(record: MeetingRecord) {
            binding.tvMeetingDateTime.text = record.formattedDateTime
            binding.tvMeetingAuthor.text = "Logged by ${record.facultyName} (Guide)"
            binding.tvMeetingNotes.text = record.notes

            // Edit and Delete buttons visible only for faculty guide
            binding.btnEditMeeting.isVisible = isFacultyGuide
            binding.btnDeleteMeeting.isVisible = isFacultyGuide

            binding.btnEditMeeting.setOnClickListener {
                onEditClicked(record)
            }

            binding.btnDeleteMeeting.setOnClickListener {
                onDeleteClicked(record)
            }

            if (!record.facultyAvatarUrl.isNullOrBlank()) {
                binding.ivMeetingAuthorAvatar.load(record.facultyAvatarUrl) {
                    crossfade(true)
                    transformations(CircleCropTransformation())
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                }
            } else {
                binding.ivMeetingAuthorAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<MeetingRecord>() {
        override fun areItemsTheSame(oldItem: MeetingRecord, newItem: MeetingRecord): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: MeetingRecord, newItem: MeetingRecord): Boolean {
            return oldItem == newItem
        }
    }
}
