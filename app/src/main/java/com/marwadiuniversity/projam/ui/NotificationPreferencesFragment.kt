package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentNotificationPreferencesBinding
import kotlinx.coroutines.launch

class NotificationPreferencesFragment : Fragment() {

    private var _binding: FragmentNotificationPreferencesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: NotificationPreferencesViewModel by viewModels {
        NotificationPreferencesViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNotificationPreferencesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupToolbar()
        setupSwitches()
        observeUiState()
    }

    private var isProgrammaticUpdate = false

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

    private fun setupSwitches() {
        binding.switchTeamInvitations.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(teamInvitations = isChecked)
        }

        binding.switchTeamActivity.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(teamActivity = isChecked)
        }

        binding.switchChatMessages.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(chatMessages = isChecked)
        }

        binding.switchGuideUpdates.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(guideUpdates = isChecked)
        }

        binding.switchMeetingUpdates.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(meetingUpdates = isChecked)
        }

        binding.switchReviewSchedule.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(reviewSchedule = isChecked)
        }

        binding.switchEvaluationUpdates.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(evaluationUpdates = isChecked)
        }

        binding.switchAnnouncements.setOnCheckedChangeListener { _, isChecked ->
            if (!isProgrammaticUpdate) viewModel.updateToggle(announcements = isChecked)
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderUi(state)
                }
            }
        }
    }

    private fun renderUi(state: NotificationPreferencesUiState) {
        val prefs = state.preferences

        isProgrammaticUpdate = true
        binding.switchTeamInvitations.isChecked = prefs.teamInvitations
        binding.switchTeamActivity.isChecked = prefs.teamActivity
        binding.switchChatMessages.isChecked = prefs.chatMessages
        binding.switchGuideUpdates.isChecked = prefs.guideUpdates
        binding.switchMeetingUpdates.isChecked = prefs.meetingUpdates
        binding.switchReviewSchedule.isChecked = prefs.reviewSchedule
        binding.switchEvaluationUpdates.isChecked = prefs.evaluationUpdates
        binding.switchAnnouncements.isChecked = prefs.announcements
        isProgrammaticUpdate = false

        // Notification Banner
        if (!state.actionSuccessMessage.isNullOrBlank()) {
            binding.tvNotificationBanner.visibility = View.VISIBLE
            binding.tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_success)
            binding.tvNotificationBanner.setTextColor(0xFF3F5F45.toInt())
            binding.tvNotificationBanner.text = state.actionSuccessMessage
        } else if (!state.errorMessage.isNullOrBlank()) {
            binding.tvNotificationBanner.visibility = View.VISIBLE
            binding.tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_error)
            binding.tvNotificationBanner.setTextColor(0xFFB85C38.toInt())
            binding.tvNotificationBanner.text = state.errorMessage
        } else {
            binding.tvNotificationBanner.visibility = View.GONE
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): NotificationPreferencesFragment = NotificationPreferencesFragment()
    }
}
