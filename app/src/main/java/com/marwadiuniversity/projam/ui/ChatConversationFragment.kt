package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.marwadiuniversity.projam.databinding.FragmentChatConversationBinding
import com.marwadiuniversity.projam.model.ChatMessage
import kotlinx.coroutines.launch

class ChatConversationFragment : Fragment() {

    private var _binding: FragmentChatConversationBinding? = null
    private val binding get() = _binding!!

    private val chatViewModel: ChatViewModel by activityViewModels {
        ChatViewModel.Factory(requireContext())
    }

    private lateinit var messagesAdapter: ChatMessagesAdapter
    private var teamId: String = ""
    private var teamName: String = ""
    private var memberCount: Int = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        teamId = arguments?.getString(ARG_TEAM_ID) ?: ""
        teamName = arguments?.getString(ARG_TEAM_NAME) ?: "Project Team"
        memberCount = arguments?.getInt(ARG_MEMBER_COUNT) ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentChatConversationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvChatConvTeamName.text = teamName
        binding.tvChatConvMemberCount.text = if (memberCount == 1) "1 member" else "$memberCount members"

        binding.btnBackChat.setOnClickListener {
            chatViewModel.onConversationClosed()
            parentFragmentManager.popBackStack()
        }

        binding.btnRetryConv.setOnClickListener {
            chatViewModel.loadConversation(teamId)
        }

        setupRecyclerView()
        setupComposer()
        observeViewModel()

        chatViewModel.loadConversation(teamId)
    }

    private fun setupRecyclerView() {
        messagesAdapter = ChatMessagesAdapter(
            onDeleteClicked = { message ->
                showDeleteConfirmationDialog(message)
            }
        )

        val layoutManager = LinearLayoutManager(requireContext()).apply {
            stackFromEnd = true
        }

        binding.rvChatMessages.layoutManager = layoutManager
        binding.rvChatMessages.adapter = messagesAdapter
    }

    private fun setupComposer() {
        binding.btnSendMessage.isEnabled = false
        binding.btnSendMessage.alpha = 0.5f

        binding.etMessageInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val hasText = !s.isNullOrBlank()
                val currentState = chatViewModel.conversationState.value
                val isSending = (currentState as? ConversationUiState.Success)?.isSending == true
                binding.btnSendMessage.isEnabled = hasText && !isSending
                binding.btnSendMessage.alpha = if (hasText && !isSending) 1.0f else 0.5f
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnSendMessage.setOnClickListener {
            val text = binding.etMessageInput.text.toString().trim()
            if (text.isNotEmpty()) {
                binding.etMessageInput.setText("")
                chatViewModel.sendMessage(teamId, text)
            }
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    chatViewModel.conversationState.collect { state ->
                        renderConversationState(state)
                    }
                }

                launch {
                    chatViewModel.deleteMessageState.collect { state ->
                        when (state) {
                            is DeleteMessageUiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                                chatViewModel.clearDeleteState()
                            }
                            is DeleteMessageUiState.Success -> {
                                chatViewModel.clearDeleteState()
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    private fun renderConversationState(state: ConversationUiState) {
        when (state) {
            is ConversationUiState.Loading -> {
                binding.progressChatLoading.isVisible = true
                binding.layoutConvError.isVisible = false
                binding.layoutConvEmpty.isVisible = false
                binding.rvChatMessages.isVisible = false
            }
            is ConversationUiState.Error -> {
                binding.progressChatLoading.isVisible = false
                binding.layoutConvError.isVisible = true
                binding.tvConvError.text = state.message
                binding.layoutConvEmpty.isVisible = false
                binding.rvChatMessages.isVisible = false
            }
            is ConversationUiState.Success -> {
                binding.progressChatLoading.isVisible = false
                binding.layoutConvError.isVisible = state.sendError != null
                binding.tvConvError.text = state.sendError ?: ""

                binding.progressSending.isVisible = state.isSending
                binding.btnSendMessage.isVisible = !state.isSending

                val hasInput = binding.etMessageInput.text?.isNotBlank() == true
                binding.btnSendMessage.isEnabled = hasInput && !state.isSending
                binding.btnSendMessage.alpha = if (hasInput && !state.isSending) 1.0f else 0.5f

                val displayList = ChatMessagesAdapter.buildDisplayList(state.messages)
                val isEmpty = displayList.isEmpty()

                binding.layoutConvEmpty.isVisible = isEmpty
                binding.rvChatMessages.isVisible = !isEmpty

                val previousCount = messagesAdapter.itemCount
                messagesAdapter.submitList(displayList) {
                    if (displayList.size > previousCount) {
                        binding.rvChatMessages.scrollToPosition(displayList.size - 1)
                    }
                }
            }
        }
    }

    private fun showDeleteConfirmationDialog(message: ChatMessage) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete Message")
            .setMessage("Are you sure you want to delete this message? This action cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                chatViewModel.deleteMessage(message.id, teamId)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        chatViewModel.onConversationClosed()
        _binding = null
    }

    companion object {
        private const val ARG_TEAM_ID = "arg_team_id"
        private const val ARG_TEAM_NAME = "arg_team_name"
        private const val ARG_MEMBER_COUNT = "arg_member_count"

        fun newInstance(
            teamId: String,
            teamName: String,
            memberCount: Int
        ): ChatConversationFragment {
            return ChatConversationFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TEAM_ID, teamId)
                    putString(ARG_TEAM_NAME, teamName)
                    putInt(ARG_MEMBER_COUNT, memberCount)
                }
            }
        }
    }
}
