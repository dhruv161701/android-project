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
import com.marwadiuniversity.projam.databinding.FragmentCreateTeamBinding
import kotlinx.coroutines.launch

class CreateTeamFragment : Fragment() {

    private var _binding: FragmentCreateTeamBinding? = null
    private val binding get() = _binding!!

    private val studentViewModel: StudentViewModel by activityViewModels {
        StudentViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCreateTeamBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackCreateTeam.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnSubmitCreateTeam.setOnClickListener {
            submitForm()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studentViewModel.createTeamState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun submitForm() {
        val teamName = binding.etTeamName.text?.toString()?.trim().orEmpty()
        val projectTitle = binding.etProjectTitle.text?.toString()?.trim().orEmpty()
        val projectDesc = binding.etProjectDesc.text?.toString()?.trim().orEmpty()

        var hasError = false

        if (teamName.isBlank()) {
            binding.tilTeamName.error = "Team name is required"
            hasError = true
        } else {
            binding.tilTeamName.error = null
        }

        if (projectTitle.isBlank()) {
            binding.tilProjectTitle.error = "Project title is required"
            hasError = true
        } else {
            binding.tilProjectTitle.error = null
        }

        if (projectDesc.isBlank()) {
            binding.tilProjectDesc.error = "Project description is required"
            hasError = true
        } else {
            binding.tilProjectDesc.error = null
        }

        if (hasError) return

        studentViewModel.createTeam(
            teamName = teamName,
            projectTitle = projectTitle,
            projectDescription = projectDesc
        )
    }

    private fun renderState(state: CreateTeamUiState) {
        when (state) {
            is CreateTeamUiState.Idle -> {
                binding.progressCreateTeam.isVisible = false
                binding.layoutCreateTeamError.isVisible = false
                binding.btnSubmitCreateTeam.isEnabled = true
            }
            is CreateTeamUiState.Loading -> {
                binding.progressCreateTeam.isVisible = true
                binding.layoutCreateTeamError.isVisible = false
                binding.btnSubmitCreateTeam.isEnabled = false
            }
            is CreateTeamUiState.Error -> {
                binding.progressCreateTeam.isVisible = false
                binding.layoutCreateTeamError.isVisible = true
                binding.tvCreateTeamError.text = state.message
                binding.btnSubmitCreateTeam.isEnabled = true
            }
            is CreateTeamUiState.Success -> {
                binding.progressCreateTeam.isVisible = false
                binding.layoutCreateTeamError.isVisible = false
                binding.btnSubmitCreateTeam.isEnabled = true
                studentViewModel.resetCreateTeamState()

                if (isAdded && !parentFragmentManager.isStateSaved) {
                    parentFragmentManager.popBackStack()
                    parentFragmentManager.beginTransaction()
                        .setCustomAnimations(
                            android.R.anim.fade_in,
                            android.R.anim.fade_out,
                            android.R.anim.fade_in,
                            android.R.anim.fade_out
                        )
                        .replace(R.id.fragment_container, MyTeamFragment.newInstance())
                        .addToBackStack(null)
                        .commitAllowingStateLoss()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = CreateTeamFragment()
    }
}
