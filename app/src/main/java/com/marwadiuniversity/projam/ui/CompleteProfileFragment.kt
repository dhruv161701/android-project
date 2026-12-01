package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentCompleteProfileBinding
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import kotlinx.coroutines.launch

class CompleteProfileFragment : Fragment() {

    private var _binding: FragmentCompleteProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCompleteProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnChangeRole.setOnClickListener {
            viewModel.backToRoleSelection()
        }

        val adapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            STANDARD_DEPARTMENTS
        )
        binding.actvDepartment.setAdapter(adapter)

        binding.btnConfirmProfile.setOnClickListener {
            val selectedDept = if (binding.layoutDepartmentSelector.visibility == View.VISIBLE) {
                binding.actvDepartment.text?.toString()?.trim()?.ifEmpty { "Computer Engineering" } ?: "Computer Engineering"
            } else {
                "Computer Engineering"
            }
            viewModel.confirmProfile(selectedDept)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    if (state is AuthUiState.ProfileConfirmation) {
                        displayProfile(state.user, state.role)
                        binding.btnConfirmProfile.isEnabled = !state.isSubmitting
                    }
                }
            }
        }
    }

    private fun displayProfile(user: UserProfile, role: UserRole) {
        binding.tvName.text = user.name.ifEmpty { "Google User" }
        binding.tvEmail.text = user.email.ifEmpty { "Verified Account" }

        binding.ivRoleIcon.setImageResource(role.iconRes)
        binding.tvRoleName.setText(role.titleRes)

        // Show department selection dropdown for all roles (Student, Faculty, HOD)
        binding.layoutDepartmentSelector.visibility = View.VISIBLE
        val initialDept = if (role == UserRole.HOD && (user.department.isNullOrBlank() || user.department == "Computer Engineering")) {
            "Civil Engineering"
        } else {
            user.department?.ifBlank { "Computer Engineering" } ?: "Computer Engineering"
        }
        binding.actvDepartment.setText(initialDept, false)

        val avatar = user.avatarUrl
        if (!avatar.isNullOrBlank()) {
            binding.ivAvatar.load(avatar) {
                crossfade(true)
                transformations(CircleCropTransformation())
                placeholder(R.drawable.ic_user_avatar_placeholder)
                error(R.drawable.ic_user_avatar_placeholder)
            }
        } else {
            binding.ivAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        val STANDARD_DEPARTMENTS = listOf(
            "Computer Engineering",
            "Information Technology",
            "Civil Engineering",
            "Mechanical Engineering",
            "Electrical Engineering",
            "Chemical Engineering"
        )

        fun newInstance() = CompleteProfileFragment()
    }
}
