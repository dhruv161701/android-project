package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentNotificationCenterBinding
import com.marwadiuniversity.projam.model.AnnouncementItem
import com.marwadiuniversity.projam.model.NotificationItem
import kotlinx.coroutines.launch

class NotificationCenterFragment : Fragment() {

    private var _binding: FragmentNotificationCenterBinding? = null
    private val binding get() = _binding!!

    private val viewModel: NotificationCenterViewModel by viewModels {
        NotificationCenterViewModel.Factory(requireContext())
    }

    private lateinit var notificationsAdapter: NotificationsAdapter
    private lateinit var announcementsAdapter: AnnouncementsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNotificationCenterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupToolbar()
        setupTabsAndFilters()
        setupRecyclerViews()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnMarkAllRead.setOnClickListener {
            viewModel.markAllAsRead()
        }

        binding.btnNotificationPreferences.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, NotificationPreferencesFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }
    }

    private fun setupTabsAndFilters() {
        binding.toggleTabs.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                when (checkedId) {
                    R.id.tab_notifications -> {
                        viewModel.selectTab(NotificationTab.NOTIFICATIONS)
                        binding.scrollFilters.visibility = View.VISIBLE
                        binding.rvNotifications.visibility = View.VISIBLE
                        binding.rvAnnouncements.visibility = View.GONE
                    }
                    R.id.tab_announcements -> {
                        viewModel.selectTab(NotificationTab.ANNOUNCEMENTS)
                        binding.scrollFilters.visibility = View.GONE
                        binding.rvNotifications.visibility = View.GONE
                        binding.rvAnnouncements.visibility = View.VISIBLE
                    }
                }
            }
        }

        binding.chipGroupFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            when (checkedIds.firstOrNull()) {
                R.id.chip_filter_all -> viewModel.selectFilter("all")
                R.id.chip_filter_unread -> viewModel.selectFilter("unread")
                R.id.chip_filter_team -> viewModel.selectCategory("team_invitation")
                R.id.chip_filter_guide -> viewModel.selectCategory("guide_update")
                R.id.chip_filter_review -> viewModel.selectCategory("review_schedule")
            }
        }
    }

    private fun setupRecyclerViews() {
        notificationsAdapter = NotificationsAdapter(
            onItemClick = { item -> handleNotificationClick(item) },
            onArchiveClick = { item -> viewModel.archiveNotification(item.id) }
        )
        binding.rvNotifications.layoutManager = LinearLayoutManager(requireContext())
        binding.rvNotifications.adapter = notificationsAdapter

        announcementsAdapter = AnnouncementsAdapter(
            onItemClick = { item -> showAnnouncementDetailDialog(item) }
        )
        binding.rvAnnouncements.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAnnouncements.adapter = announcementsAdapter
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

    private fun renderUi(state: NotificationCenterUiState) {
        binding.progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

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

        // Tab titles with badge counts
        val notifLabel = if (state.unreadCount > 0) "Notifications (${state.unreadCount})" else "Notifications"
        binding.tabNotifications.text = notifLabel

        // Update list contents
        notificationsAdapter.submitList(state.notifications)
        announcementsAdapter.submitList(state.announcements)

        // Empty state check
        val isCurrentListEmpty = if (state.selectedTab == NotificationTab.NOTIFICATIONS) {
            state.notifications.isEmpty()
        } else {
            state.announcements.isEmpty()
        }

        if (isCurrentListEmpty && !state.isLoading) {
            binding.layoutEmptyState.visibility = View.VISIBLE
            binding.tvEmptyTitle.text = if (state.selectedTab == NotificationTab.NOTIFICATIONS) {
                "All Caught Up!"
            } else {
                "No Announcements"
            }
            binding.tvEmptySubtitle.text = if (state.selectedTab == NotificationTab.NOTIFICATIONS) {
                "You have no notifications in this category."
            } else {
                "There are no active broadcasts or circulars for your department."
            }
        } else {
            binding.layoutEmptyState.visibility = View.GONE
        }
    }

    private fun handleNotificationClick(item: NotificationItem) {
        viewModel.markNotificationAsRead(item.id)

        // Check if there is an existing navigable screen
        when (item.entityType?.lowercase()) {
            "team" -> {
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, MyTeamFragment.newInstance())
                    .addToBackStack(null)
                    .commit()
            }
            "guide_request" -> {
                val targetId = item.entityId ?: ""
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, FindGuideFragment.newInstance(targetId))
                    .addToBackStack(null)
                    .commit()
            }
            "meeting" -> {
                val targetId = item.entityId ?: ""
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, MeetingRecordsFragment.newInstance(targetId))
                    .addToBackStack(null)
                    .commit()
            }
            "chat" -> {
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, TeamChatListFragment.newInstance())
                    .addToBackStack(null)
                    .commit()
            }
            "result" -> {
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, StudentResultsPortalFragment.newInstance())
                    .addToBackStack(null)
                    .commit()
            }
            else -> {
                showNotificationDetailDialog(item)
            }
        }
    }

    private fun showNotificationDetailDialog(item: NotificationItem) {
        val dialog = BottomSheetDialog(requireContext())
        val dialogView = layoutInflater.inflate(R.layout.dialog_notification_detail, null)
        dialog.setContentView(dialogView)

        dialogView.findViewById<TextView>(R.id.tv_detail_title).text = item.title
        dialogView.findViewById<TextView>(R.id.tv_detail_category).text = item.categoryEnum.displayLabel
        dialogView.findViewById<TextView>(R.id.tv_detail_timestamp).text = item.createdAt
        dialogView.findViewById<TextView>(R.id.tv_detail_message).text = item.message

        val senderText = if (!item.senderName.isNullOrBlank()) {
            "From: ${item.senderName}"
        } else if (!item.entityType.isNullOrBlank()) {
            "Reference: ${item.entityType.replaceFirstChar { it.uppercase() }}"
        } else {
            "Projam Alert System"
        }
        dialogView.findViewById<TextView>(R.id.tv_detail_sender).text = senderText

        val btnAction = dialogView.findViewById<Button>(R.id.btn_detail_action)
        if (item.hasNavigableEntity) {
            btnAction.visibility = View.VISIBLE
            btnAction.text = "Go to ${item.entityType?.replaceFirstChar { it.uppercase() }}"
            btnAction.setOnClickListener {
                dialog.dismiss()
                handleNotificationClick(item)
            }
        } else {
            btnAction.visibility = View.GONE
        }

        dialogView.findViewById<Button>(R.id.btn_detail_close).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showAnnouncementDetailDialog(item: AnnouncementItem) {
        viewModel.showAnnouncementDetail(item)

        val dialog = BottomSheetDialog(requireContext())
        val dialogView = layoutInflater.inflate(R.layout.dialog_announcement_detail, null)
        dialog.setContentView(dialogView)

        dialogView.findViewById<TextView>(R.id.tv_detail_ann_title).text = item.title
        dialogView.findViewById<TextView>(R.id.tv_detail_ann_category).text = item.formattedCategory
        dialogView.findViewById<TextView>(R.id.tv_detail_ann_audience).text = item.formattedAudience
        dialogView.findViewById<TextView>(R.id.tv_detail_ann_date).text = item.publishedAt ?: item.createdAt
        dialogView.findViewById<TextView>(R.id.tv_detail_ann_message).text = item.message
        dialogView.findViewById<TextView>(R.id.tv_detail_ann_author).text =
            "Published by: ${item.authorName ?: (item.departmentName ?: "Department Office")}"

        val btnAttachment = dialogView.findViewById<Button>(R.id.btn_detail_ann_attachment)
        if (!item.attachmentUrl.isNullOrBlank()) {
            btnAttachment.visibility = View.VISIBLE
            val label = if (!item.attachmentName.isNullOrBlank()) "View ${item.attachmentName}" else "View Attached Paper / Document"
            btnAttachment.text = label
            btnAttachment.setOnClickListener {
                try {
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(item.attachmentUrl))
                    startActivity(intent)
                } catch (e: Exception) {
                    android.widget.Toast.makeText(requireContext(), "Unable to open document: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            btnAttachment.visibility = View.GONE
        }

        dialogView.findViewById<Button>(R.id.btn_detail_ann_close).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): NotificationCenterFragment = NotificationCenterFragment()
    }
}
