package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.DialogGuideRequestDetailsBinding
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.GuideRequestStatus
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class GuideRequestDetailsDialogFragment : BottomSheetDialogFragment() {

    private var _binding: DialogGuideRequestDetailsBinding? = null
    private val binding get() = _binding!!

    private var request: GuideRequest? = null
    private var isFacultyView: Boolean = false
    private var isStudentLeaderView: Boolean = false

    var onAcceptClicked: ((GuideRequest) -> Unit)? = null
    var onRejectClicked: ((GuideRequest) -> Unit)? = null
    var onCancelClicked: ((GuideRequest) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogGuideRequestDetailsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnCloseDetails.setOnClickListener {
            dismiss()
        }

        request?.let { req ->
            bindDetails(req)
        }
    }

    fun setRequest(
        req: GuideRequest,
        isFaculty: Boolean = false,
        isLeader: Boolean = false
    ) {
        this.request = req
        this.isFacultyView = isFaculty
        this.isStudentLeaderView = isLeader
        if (_binding != null) {
            bindDetails(req)
        }
    }

    private fun bindDetails(req: GuideRequest) {
        val context = requireContext()

        binding.tvDetailsTeamName.text = req.teamName.ifEmpty { "Project Team" }
        binding.tvDetailsProjectTitle.text = req.projectTitle.ifEmpty { "Project Details" }
        binding.tvDetailsProjectDesc.text = req.projectDescription.ifEmpty { "No project description provided." }

        val leaderStr = if (req.leaderEmail.isNotBlank()) {
            "${req.leaderName} (${req.leaderEmail})"
        } else {
            req.leaderName
        }
        binding.tvDetailsLeaderInfo.text = leaderStr

        val count = req.membersCount
        binding.tvDetailsMembersInfo.text = "Team Members: $count ${if (count == 1) "student" else "students"}"
        binding.tvDetailsTimestamp.text = "Submitted: ${formatTimestamp(req.createdAt)}"

        // Status badge
        when (req.status) {
            GuideRequestStatus.PENDING -> {
                binding.tvDetailsStatusBadge.text = "Pending"
                binding.tvDetailsStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning))
                binding.tvDetailsStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_banner_warning)
            }
            GuideRequestStatus.ACCEPTED -> {
                binding.tvDetailsStatusBadge.text = "Accepted"
                binding.tvDetailsStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                binding.tvDetailsStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_banner_success)
            }
            GuideRequestStatus.REJECTED -> {
                binding.tvDetailsStatusBadge.text = "Rejected"
                binding.tvDetailsStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.error))
                binding.tvDetailsStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_banner_error)
            }
            GuideRequestStatus.CANCELLED -> {
                binding.tvDetailsStatusBadge.text = "Cancelled"
                binding.tvDetailsStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.muted_text))
                binding.tvDetailsStatusBadge.background = ContextCompat.getDrawable(context, R.drawable.bg_badge)
            }
        }

        // Rejection remarks
        if (req.status == GuideRequestStatus.REJECTED && !req.rejectionRemarks.isNullOrBlank()) {
            binding.tvDetailsRemarks.text = req.rejectionRemarks
            binding.layoutDetailsRemarks.visibility = View.VISIBLE
        } else {
            binding.layoutDetailsRemarks.visibility = View.GONE
        }

        // Buttons
        if (req.isPending && isFacultyView) {
            binding.btnDetailsAccept.visibility = View.VISIBLE
            binding.btnDetailsReject.visibility = View.VISIBLE
            binding.btnDetailsCancel.visibility = View.GONE

            binding.btnDetailsAccept.setOnClickListener {
                dismiss()
                onAcceptClicked?.invoke(req)
            }
            binding.btnDetailsReject.setOnClickListener {
                dismiss()
                onRejectClicked?.invoke(req)
            }
        } else if (req.isPending && isStudentLeaderView) {
            binding.btnDetailsAccept.visibility = View.GONE
            binding.btnDetailsReject.visibility = View.GONE
            binding.btnDetailsCancel.visibility = View.VISIBLE

            binding.btnDetailsCancel.setOnClickListener {
                dismiss()
                onCancelClicked?.invoke(req)
            }
        } else {
            binding.btnDetailsAccept.visibility = View.GONE
            binding.btnDetailsReject.visibility = View.GONE
            binding.btnDetailsCancel.visibility = View.GONE
        }
    }

    private fun formatTimestamp(isoString: String): String {
        if (isoString.isBlank()) return "Recently"
        return try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            inputFormat.timeZone = TimeZone.getTimeZone("UTC")
            val date = inputFormat.parse(isoString) ?: return isoString
            val outputFormat = SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.getDefault())
            outputFormat.format(date)
        } catch (_: Exception) {
            isoString
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(
            request: GuideRequest,
            isFaculty: Boolean = false,
            isLeader: Boolean = false
        ): GuideRequestDetailsDialogFragment {
            return GuideRequestDetailsDialogFragment().apply {
                setRequest(request, isFaculty, isLeader)
            }
        }
    }
}
