package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentTeamChatListBinding
import com.marwadiuniversity.projam.model.TeamConversation
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class TeamChatListFragment : Fragment() {

    private var _binding: FragmentTeamChatListBinding? = null
    private val binding get() = _binding!!

    private val chatViewModel: ChatViewModel by activityViewModels {
        ChatViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTeamChatListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackChatList.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnRetryChatList.setOnClickListener {
            chatViewModel.loadChatList()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                chatViewModel.chatListState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        chatViewModel.loadChatList()
    }

    private fun renderState(state: TeamChatListUiState) {
        when (state) {
            is TeamChatListUiState.Loading -> {
                binding.progressChatList.isVisible = true
                binding.layoutChatListError.isVisible = false
                binding.layoutChatNoTeam.isVisible = false
                binding.cardTeamConversation.isVisible = false
            }
            is TeamChatListUiState.NoTeam -> {
                binding.progressChatList.isVisible = false
                binding.layoutChatListError.isVisible = false
                binding.layoutChatNoTeam.isVisible = true
                binding.cardTeamConversation.isVisible = false
            }
            is TeamChatListUiState.Error -> {
                binding.progressChatList.isVisible = false
                binding.layoutChatListError.isVisible = true
                binding.tvChatListError.text = state.message
                binding.layoutChatNoTeam.isVisible = false
                binding.cardTeamConversation.isVisible = false
            }
            is TeamChatListUiState.Success -> {
                binding.progressChatList.isVisible = false
                binding.layoutChatListError.isVisible = false
                binding.layoutChatNoTeam.isVisible = false
                binding.cardTeamConversation.isVisible = true
                bindConversation(state.conversation)
            }
        }
    }

    private fun bindConversation(conversation: TeamConversation) {
        binding.tvChatTeamName.text = conversation.teamName
        binding.tvChatMemberCount.text = if (conversation.memberCount == 1) {
            "1 Member"
        } else {
            "${conversation.memberCount} Members"
        }

        val lastMsg = conversation.lastMessageText
        if (!lastMsg.isNullOrBlank()) {
            val senderPrefix = if (!conversation.lastMessageSenderName.isNullOrBlank()) {
                "${conversation.lastMessageSenderName}: "
            } else ""
            binding.tvChatLastMessage.text = "$senderPrefix$lastMsg"
        } else {
            binding.tvChatLastMessage.text = "No messages yet. Tap to start chatting."
        }

        binding.tvChatLastTime.text = formatTime(conversation.lastMessageAt)

        if (conversation.unreadCount > 0) {
            binding.tvChatUnreadBadge.isVisible = true
            binding.tvChatUnreadBadge.text = "${conversation.unreadCount} New"
        } else {
            binding.tvChatUnreadBadge.isVisible = false
        }

        binding.cardTeamConversation.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(
                    R.id.fragment_container,
                    ChatConversationFragment.newInstance(
                        teamId = conversation.teamId,
                        teamName = conversation.teamName,
                        memberCount = conversation.memberCount
                    )
                )
                .addToBackStack(null)
                .commit()
        }
    }

    private fun formatTime(isoString: String?): String {
        if (isoString.isNullOrBlank()) return ""
        val formats = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (format in formats) {
            try {
                val sdf = SimpleDateFormat(format, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val date = sdf.parse(isoString)
                if (date != null) {
                    val outFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                    return outFmt.format(date)
                }
            } catch (_: Exception) { }
        }
        return ""
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): TeamChatListFragment = TeamChatListFragment()
    }
}
