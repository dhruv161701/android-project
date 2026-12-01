package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import coil.transform.CircleCropTransformation
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.imageview.ShapeableImageView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentInviteMembersBinding
import com.marwadiuniversity.projam.model.EligibleStudent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class InviteMembersFragment : Fragment() {

    private var _binding: FragmentInviteMembersBinding? = null
    private val binding get() = _binding!!

    private val studentViewModel: StudentViewModel by activityViewModels {
        StudentViewModel.Factory(requireContext())
    }

    private var teamId: String = ""
    private var searchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        teamId = arguments?.getString(ARG_TEAM_ID).orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInviteMembersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackInviteMembers.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.etSearchStudent.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val query = binding.etSearchStudent.text?.toString().orEmpty()
                studentViewModel.searchStudents(query, teamId)
                true
            } else {
                false
            }
        }

        binding.etSearchStudent.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString().orEmpty()
                searchJob?.cancel()
                if (query.trim().length >= 2) {
                    searchJob = viewLifecycleOwner.lifecycleScope.launch {
                        delay(400)
                        studentViewModel.searchStudents(query, teamId)
                    }
                } else if (query.trim().isEmpty()) {
                    binding.layoutSearchResults.removeAllViews()
                    binding.layoutSearchEmpty.isVisible = false
                    binding.layoutSearchError.isVisible = false
                    binding.progressSearchStudents.isVisible = false
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studentViewModel.inviteMembersState.collect { state ->
                    renderSearchState(state)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studentViewModel.sendInviteState.collect { state ->
                    renderSendInviteState(state)
                }
            }
        }
    }

    private fun renderSearchState(state: InviteMembersUiState) {
        when (state) {
            is InviteMembersUiState.Idle -> {
                binding.progressSearchStudents.isVisible = false
                binding.layoutSearchEmpty.isVisible = false
                binding.layoutSearchError.isVisible = false
                binding.layoutSearchResults.removeAllViews()
            }
            is InviteMembersUiState.Searching -> {
                binding.progressSearchStudents.isVisible = true
                binding.layoutSearchEmpty.isVisible = false
                binding.layoutSearchError.isVisible = false
            }
            is InviteMembersUiState.Results -> {
                binding.progressSearchStudents.isVisible = false
                binding.layoutSearchEmpty.isVisible = false
                binding.layoutSearchError.isVisible = false
                bindStudentResults(state.students)
            }
            is InviteMembersUiState.Empty -> {
                binding.progressSearchStudents.isVisible = false
                binding.layoutSearchEmpty.isVisible = true
                binding.layoutSearchError.isVisible = false
                binding.layoutSearchResults.removeAllViews()
            }
            is InviteMembersUiState.Error -> {
                binding.progressSearchStudents.isVisible = false
                binding.layoutSearchEmpty.isVisible = false
                binding.layoutSearchError.isVisible = true
                binding.tvSearchError.text = state.message
                binding.layoutSearchResults.removeAllViews()
            }
        }
    }

    private fun renderSendInviteState(state: SendInviteUiState) {
        when (state) {
            is SendInviteUiState.Idle -> {}
            is SendInviteUiState.Sending -> {}
            is SendInviteUiState.Success -> {
                Toast.makeText(
                    requireContext(),
                    "Invitation sent to ${state.studentName}!",
                    Toast.LENGTH_SHORT
                ).show()
                studentViewModel.resetSendInviteState()
            }
            is SendInviteUiState.Error -> {
                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                studentViewModel.resetSendInviteState()
            }
        }
    }

    private fun bindStudentResults(students: List<EligibleStudent>) {
        binding.layoutSearchResults.removeAllViews()
        val density = resources.displayMetrics.density

        students.forEach { student ->
            val card = MaterialCardView(requireContext()).apply {
                radius = 14f * density
                strokeColor = requireContext().getColor(R.color.card_border)
                strokeWidth = (1f * density).toInt()
                setCardBackgroundColor(requireContext().getColor(R.color.card_surface))
                elevation = 0f
                val params = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin = (12f * density).toInt()
                layoutParams = params
            }

            val rootRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                val p = (16f * density).toInt()
                setPadding(p, p, p, p)
            }

            val topRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }

            val avatarSize = (44f * density).toInt()
            val avatar = ShapeableImageView(requireContext()).apply {
                layoutParams = ViewGroup.LayoutParams(avatarSize, avatarSize)
                if (!student.avatarUrl.isNullOrBlank()) {
                    load(student.avatarUrl) {
                        crossfade(true)
                        transformations(CircleCropTransformation())
                        placeholder(R.drawable.ic_user_avatar_placeholder)
                        error(R.drawable.ic_user_avatar_placeholder)
                    }
                } else {
                    setImageResource(R.drawable.ic_user_avatar_placeholder)
                }
            }

            val infoCol = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                lp.marginStart = (12f * density).toInt()
                layoutParams = lp
            }

            val nameView = TextView(requireContext()).apply {
                text = student.fullName
                setTextColor(requireContext().getColor(R.color.primary_text))
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            val emailView = TextView(requireContext()).apply {
                text = student.email
                setTextColor(requireContext().getColor(R.color.secondary_text))
                textSize = 12f
                setPadding(0, (2f * density).toInt(), 0, 0)
            }

            infoCol.addView(nameView)
            infoCol.addView(emailView)

            topRow.addView(avatar)
            topRow.addView(infoCol)
            rootRow.addView(topRow)

            // Bottom action / status row
            val actionRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = (12f * density).toInt()
                layoutParams = lp
            }

            when {
                student.hasActiveTeam -> {
                    val badge = TextView(requireContext()).apply {
                        text = "Belongs to Active Team"
                        setTextColor(requireContext().getColor(R.color.muted_text))
                        textSize = 11f
                        setBackgroundResource(R.drawable.bg_badge)
                        val h = (10f * density).toInt()
                        val v = (4f * density).toInt()
                        setPadding(h, v, h, v)
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }
                    actionRow.addView(badge)
                }
                student.isInvitedToTeam -> {
                    val badge = TextView(requireContext()).apply {
                        text = "Invitation Pending"
                        setTextColor(requireContext().getColor(R.color.primary_warm_saffron))
                        textSize = 11f
                        setBackgroundResource(R.drawable.bg_banner_warning)
                        val h = (10f * density).toInt()
                        val v = (4f * density).toInt()
                        setPadding(h, v, h, v)
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }
                    actionRow.addView(badge)
                }
                else -> {
                    val spacer = View(requireContext()).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
                    }
                    val btnInvite = MaterialButton(
                        requireContext(),
                        null,
                        com.google.android.material.R.attr.materialButtonStyle
                    ).apply {
                        text = "Invite"
                        setTextColor(requireContext().getColor(R.color.white))
                        textSize = 13f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        backgroundTintList = requireContext().getColorStateList(R.color.primary_warm_saffron)
                        cornerRadius = (10f * density).toInt()
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            (42f * density).toInt()
                        )
                        setOnClickListener {
                            studentViewModel.sendInvitation(teamId, student)
                        }
                    }
                    actionRow.addView(spacer)
                    actionRow.addView(btnInvite)
                }
            }

            rootRow.addView(actionRow)
            card.addView(rootRow)
            binding.layoutSearchResults.addView(card)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        searchJob?.cancel()
        _binding = null
    }

    companion object {
        private const val ARG_TEAM_ID = "arg_team_id"

        fun newInstance(teamId: String): InviteMembersFragment {
            return InviteMembersFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TEAM_ID, teamId)
                }
            }
        }
    }
}
