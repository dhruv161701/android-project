package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemGuideRequestBinding
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.GuideRequestStatus
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class GuideRequestsAdapter(
    private val onAcceptClicked: (GuideRequest) -> Unit,
    private val onRejectClicked: (GuideRequest) -> Unit,
    private val onRequestDetailsClicked: (GuideRequest) -> Unit
) : ListAdapter<GuideRequest, GuideRequestsAdapter.RequestViewHolder>(RequestDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RequestViewHolder {
        val binding = ItemGuideRequestBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RequestViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RequestViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class RequestViewHolder(
        private val binding: ItemGuideRequestBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(request: GuideRequest) {
            val context = binding.root.context

            binding.tvReqTeamName.text = request.teamName.ifEmpty { "Project Team" }
            binding.tvReqProjectTitle.text = request.projectTitle.ifEmpty { "Project Details" }

            if (request.projectDescription.isNotBlank()) {
                binding.tvReqProjectDesc.text = request.projectDescription
                binding.tvReqProjectDesc.visibility = View.VISIBLE
            } else {
                binding.tvReqProjectDesc.visibility = View.GONE
            }

            val leaderStr = if (request.leaderEmail.isNotBlank()) {
                "${request.leaderName} (${request.leaderEmail})"
            } else {
                request.leaderName
            }
            binding.tvReqLeaderInfo.text = "Leader: $leaderStr"

            val count = request.membersCount
            binding.tvReqMembersCount.text = "$count ${if (count == 1) "member" else "members"}"

            binding.tvReqDate.text = formatTimestamp(request.createdAt)

            // Status badge styling
            when (request.status) {
                GuideRequestStatus.PENDING -> {
                    binding.tvReqStatusBadge.text = "Pending"
                    binding.tvReqStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning))
                    binding.tvReqStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_banner_warning)
                }
                GuideRequestStatus.ACCEPTED -> {
                    binding.tvReqStatusBadge.text = "Accepted"
                    binding.tvReqStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                    binding.tvReqStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_banner_success)
                }
                GuideRequestStatus.REJECTED -> {
                    binding.tvReqStatusBadge.text = "Rejected"
                    binding.tvReqStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.error))
                    binding.tvReqStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_banner_error)
                }
                GuideRequestStatus.CANCELLED -> {
                    binding.tvReqStatusBadge.text = "Cancelled"
                    binding.tvReqStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.muted_text))
                    binding.tvReqStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_badge)
                }
            }

            // Rejection remarks
            if (request.status == GuideRequestStatus.REJECTED && !request.rejectionRemarks.isNullOrBlank()) {
                binding.tvReqRejectionRemarks.text = request.rejectionRemarks
                binding.layoutReqRejectionRemarks.visibility = View.VISIBLE
            } else {
                binding.layoutReqRejectionRemarks.visibility = View.GONE
            }

            // Actions for Pending requests
            if (request.isPending) {
                binding.layoutReqActions.visibility = View.VISIBLE
                binding.btnReqAccept.setOnClickListener { onAcceptClicked(request) }
                binding.btnReqReject.setOnClickListener { onRejectClicked(request) }
            } else {
                binding.layoutReqActions.visibility = View.GONE
            }

            binding.root.setOnClickListener {
                onRequestDetailsClicked(request)
            }
        }

        private fun formatTimestamp(isoString: String): String {
            if (isoString.isBlank()) return "Recently"
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                val date = inputFormat.parse(isoString) ?: return isoString
                val outputFormat = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                outputFormat.format(date)
            } catch (_: Exception) {
                isoString.take(10)
            }
        }
    }

    private class RequestDiffCallback : DiffUtil.ItemCallback<GuideRequest>() {
        override fun areItemsTheSame(oldItem: GuideRequest, newItem: GuideRequest): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: GuideRequest, newItem: GuideRequest): Boolean {
            return oldItem == newItem
        }
    }
}
