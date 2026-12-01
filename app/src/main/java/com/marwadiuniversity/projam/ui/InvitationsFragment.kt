package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentInvitationsBinding
import com.marwadiuniversity.projam.model.TeamInvitation
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

class InvitationsFragment : Fragment() {

    private var _binding: FragmentInvitationsBinding? = null
    private val binding get() = _binding!!

    private val studentViewModel: StudentViewModel by activityViewModels {
        StudentViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInvitationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackInvitations.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnRetryInvitations.setOnClickListener {
            studentViewModel.loadReceivedInvitations()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studentViewModel.invitationsState.collect { state ->
                    renderState(state)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studentViewModel.memberActionState.collect { state ->
                    renderMemberActionState(state)
                }
            }
        }

        studentViewModel.loadReceivedInvitations()
    }

    private fun renderState(state: InvitationsUiState) {
        when (state) {
            is InvitationsUiState.Loading -> {
                binding.progressInvitations.isVisible = true
                binding.layoutInvitationsEmpty.isVisible = false
                binding.layoutInvitationsError.isVisible = false
                binding.layoutInvitationsList.removeAllViews()
            }
            is InvitationsUiState.Success -> {
                binding.progressInvitations.isVisible = false
                binding.layoutInvitationsEmpty.isVisible = false
                binding.layoutInvitationsError.isVisible = false
                bindInvitationsList(state.invitations)
            }
            is InvitationsUiState.Empty -> {
                binding.progressInvitations.isVisible = false
                binding.layoutInvitationsEmpty.isVisible = true
                binding.layoutInvitationsError.isVisible = false
                binding.layoutInvitationsList.removeAllViews()
            }
            is InvitationsUiState.Error -> {
                binding.progressInvitations.isVisible = false
                binding.layoutInvitationsEmpty.isVisible = false
                binding.layoutInvitationsError.isVisible = true
                binding.tvInvitationsError.text = state.message
                binding.layoutInvitationsList.removeAllViews()
            }
        }
    }

    private fun renderMemberActionState(state: MemberActionUiState) {
        when (state) {
            is MemberActionUiState.Idle -> {}
            is MemberActionUiState.Loading -> {}
            is MemberActionUiState.Success -> {
                Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                studentViewModel.resetMemberActionState()
            }
            is MemberActionUiState.Error -> {
                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                studentViewModel.resetMemberActionState()
            }
        }
    }

    private fun bindInvitationsList(invitations: List<TeamInvitation>) {
        binding.layoutInvitationsList.removeAllViews()
        val density = resources.displayMetrics.density

        invitations.forEach { invitation ->
            val card = MaterialCardView(requireContext()).apply {
                radius = 16f * density
                strokeColor = requireContext().getColor(R.color.card_border)
                strokeWidth = (1f * density).toInt()
                setCardBackgroundColor(requireContext().getColor(R.color.card_surface))
                elevation = 0f
                val params = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin = (14f * density).toInt()
                layoutParams = params
            }

            val cardContent = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                val p = (18f * density).toInt()
                setPadding(p, p, p, p)
            }

            // Top Header: Team Name + Status Badge
            val headerRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }

            val teamNameView = TextView(requireContext()).apply {
                text = invitation.teamName
                setTextColor(requireContext().getColor(R.color.primary_text))
                textSize = 17f
                setTypeface(null, android.graphics.Typeface.BOLD)
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                layoutParams = lp
            }

            val statusBadge = TextView(requireContext()).apply {
                text = invitation.statusFormatted
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                val h = (10f * density).toInt()
                val v = (4f * density).toInt()
                setPadding(h, v, h, v)

                when (invitation.status.lowercase()) {
                    "accepted" -> {
                        setBackgroundResource(R.drawable.bg_banner_success)
                        setTextColor(requireContext().getColor(R.color.secondary_deep_olive))
                    }
                    "rejected" -> {
                        setBackgroundResource(R.drawable.bg_banner_error)
                        setTextColor(requireContext().getColor(R.color.error))
                    }
                    "expired" -> {
                        setBackgroundResource(R.drawable.bg_badge)
                        setTextColor(requireContext().getColor(R.color.muted_text))
                    }
                    else -> {
                        setBackgroundResource(R.drawable.bg_banner_warning)
                        setTextColor(requireContext().getColor(R.color.primary_warm_saffron))
                    }
                }
            }

            headerRow.addView(teamNameView)
            headerRow.addView(statusBadge)
            cardContent.addView(headerRow)

            // Project Title
            val titleLabel = TextView(requireContext()).apply {
                text = "Project Proposal"
                setTextColor(requireContext().getColor(R.color.muted_text))
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, (10f * density).toInt(), 0, 0)
            }
            val titleView = TextView(requireContext()).apply {
                text = invitation.projectTitle
                setTextColor(requireContext().getColor(R.color.primary_text))
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, (2f * density).toInt(), 0, 0)
            }
            cardContent.addView(titleLabel)
            cardContent.addView(titleView)

            // Invited by
            val senderInfo = TextView(requireContext()).apply {
                text = "Invited by ${invitation.senderName}"
                setTextColor(requireContext().getColor(R.color.secondary_text))
                textSize = 12f
                setPadding(0, (8f * density).toInt(), 0, 0)
            }
            cardContent.addView(senderInfo)

            // Date
            val dateView = TextView(requireContext()).apply {
                text = formatInvitationDate(invitation.createdAt)
                setTextColor(requireContext().getColor(R.color.muted_text))
                textSize = 11f
                setPadding(0, (2f * density).toInt(), 0, 0)
            }
            cardContent.addView(dateView)

            // Actions for Pending Invitation
            if (invitation.isPending) {
                val divider = View(requireContext()).apply {
                    val lp = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        (1f * density).toInt()
                    )
                    lp.topMargin = (14f * density).toInt()
                    lp.bottomMargin = (12f * density).toInt()
                    layoutParams = lp
                    setBackgroundColor(requireContext().getColor(R.color.subtle_border))
                }
                cardContent.addView(divider)

                val buttonRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.END
                }

                val btnReject = MaterialButton(
                    requireContext(),
                    null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle
                ).apply {
                    text = "Reject"
                    setTextColor(requireContext().getColor(R.color.tertiary_terracotta))
                    textSize = 12f
                    strokeColor = requireContext().getColorStateList(R.color.card_border)
                    strokeWidth = (1f * density).toInt()
                    cornerRadius = (10f * density).toInt()
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        (40f * density).toInt()
                    )
                    setOnClickListener {
                        confirmRejectInvitation(invitation)
                    }
                }

                val btnAccept = MaterialButton(
                    requireContext(),
                    null,
                    com.google.android.material.R.attr.materialButtonStyle
                ).apply {
                    text = "Accept"
                    setTextColor(requireContext().getColor(R.color.white))
                    textSize = 12f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    backgroundTintList = requireContext().getColorStateList(R.color.secondary_deep_olive)
                    cornerRadius = (10f * density).toInt()
                    val lp = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        (40f * density).toInt()
                    )
                    lp.marginStart = (10f * density).toInt()
                    layoutParams = lp
                    setOnClickListener {
                        confirmAcceptInvitation(invitation)
                    }
                }

                buttonRow.addView(btnReject)
                buttonRow.addView(btnAccept)
                cardContent.addView(buttonRow)
            }

            card.addView(cardContent)
            binding.layoutInvitationsList.addView(card)
        }
    }

    private fun confirmAcceptInvitation(invitation: TeamInvitation) {
        AlertDialog.Builder(requireContext())
            .setTitle("Accept Invitation")
            .setMessage("Do you want to join \"${invitation.teamName}\"? You will become an active member of this team.")
            .setPositiveButton("Accept") { _, _ ->
                studentViewModel.acceptInvitation(invitation)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmRejectInvitation(invitation: TeamInvitation) {
        AlertDialog.Builder(requireContext())
            .setTitle("Reject Invitation")
            .setMessage("Are you sure you want to decline the invitation to join \"${invitation.teamName}\"?")
            .setPositiveButton("Decline") { _, _ ->
                studentViewModel.rejectInvitation(invitation)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun formatInvitationDate(isoString: String?): String {
        if (isoString.isNullOrBlank()) return "Received recently"
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(isoString.take(10))
            val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.US)
            if (date != null) "Received on ${formatter.format(date)}" else "Received on ${isoString.take(10)}"
        } catch (_: Exception) {
            "Received recently"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = InvitationsFragment()
    }
}
