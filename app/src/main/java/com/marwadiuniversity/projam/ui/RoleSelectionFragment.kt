package com.marwadiuniversity.projam.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.card.MaterialCardView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentRoleSelectionBinding
import com.marwadiuniversity.projam.model.UserRole
import kotlinx.coroutines.launch

class RoleSelectionFragment : Fragment() {

    private var _binding: FragmentRoleSelectionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRoleSelectionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.cardRoleStudent.setOnClickListener {
            viewModel.selectRole(UserRole.STUDENT)
        }
        binding.cardRoleGuide.setOnClickListener {
            viewModel.selectRole(UserRole.FACULTY)
        }
        binding.cardRoleHod.setOnClickListener {
            viewModel.selectRole(UserRole.HOD)
        }

        binding.btnContinueRole.setOnClickListener {
            viewModel.continueFromRoleSelection()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    if (state is AuthUiState.RoleSelection) {
                        updateRoleSelection(state.selectedRole)
                    }
                }
            }
        }
    }

    private fun updateRoleSelection(selectedRole: UserRole?) {
        binding.btnContinueRole.isEnabled = (selectedRole != null)

        val selectedBorderColor = ContextCompat.getColor(requireContext(), R.color.primary_warm_saffron)
        val defaultBorderColor = ContextCompat.getColor(requireContext(), R.color.card_border)
        val selectedBgColor = ContextCompat.getColor(requireContext(), R.color.role_selected_background)
        val defaultBgColor = ContextCompat.getColor(requireContext(), R.color.card_surface)

        val density = resources.displayMetrics.density
        val selectedStrokeWidth = (2 * density).toInt()
        val defaultStrokeWidth = (1 * density).toInt()

        applyCardState(
            card = binding.cardRoleStudent,
            checkView = binding.ivCheckStudent,
            isSelected = selectedRole == UserRole.STUDENT,
            selectedBorderColor = selectedBorderColor,
            defaultBorderColor = defaultBorderColor,
            selectedBgColor = selectedBgColor,
            defaultBgColor = defaultBgColor,
            selectedStrokeWidth = selectedStrokeWidth,
            defaultStrokeWidth = defaultStrokeWidth
        )

        applyCardState(
            card = binding.cardRoleGuide,
            checkView = binding.ivCheckGuide,
            isSelected = selectedRole == UserRole.FACULTY,
            selectedBorderColor = selectedBorderColor,
            defaultBorderColor = defaultBorderColor,
            selectedBgColor = selectedBgColor,
            defaultBgColor = defaultBgColor,
            selectedStrokeWidth = selectedStrokeWidth,
            defaultStrokeWidth = defaultStrokeWidth
        )

        applyCardState(
            card = binding.cardRoleHod,
            checkView = binding.ivCheckHod,
            isSelected = selectedRole == UserRole.HOD,
            selectedBorderColor = selectedBorderColor,
            defaultBorderColor = defaultBorderColor,
            selectedBgColor = selectedBgColor,
            defaultBgColor = defaultBgColor,
            selectedStrokeWidth = selectedStrokeWidth,
            defaultStrokeWidth = defaultStrokeWidth
        )
    }

    private fun applyCardState(
        card: MaterialCardView,
        checkView: View,
        isSelected: Boolean,
        selectedBorderColor: Int,
        defaultBorderColor: Int,
        selectedBgColor: Int,
        defaultBgColor: Int,
        selectedStrokeWidth: Int,
        defaultStrokeWidth: Int
    ) {
        if (isSelected) {
            card.strokeColor = selectedBorderColor
            card.strokeWidth = selectedStrokeWidth
            card.setCardBackgroundColor(ColorStateList.valueOf(selectedBgColor))
            checkView.isVisible = true
        } else {
            card.strokeColor = defaultBorderColor
            card.strokeWidth = defaultStrokeWidth
            card.setCardBackgroundColor(ColorStateList.valueOf(defaultBgColor))
            checkView.isVisible = false
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = RoleSelectionFragment()
    }
}
