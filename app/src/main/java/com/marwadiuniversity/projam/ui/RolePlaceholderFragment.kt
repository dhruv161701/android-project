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
import com.marwadiuniversity.projam.databinding.FragmentRolePlaceholderBinding
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import kotlinx.coroutines.launch

class RolePlaceholderFragment : Fragment() {

    private var _binding: FragmentRolePlaceholderBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRolePlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnLogout.setOnClickListener {
            viewModel.signOut()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    if (state is AuthUiState.AuthenticatedPlaceholder) {
                        displayPlaceholder(state.user, state.role)
                    }
                }
            }
        }
    }

    private fun displayPlaceholder(user: UserProfile, role: UserRole) {
        val firstName = user.name.split(" ").firstOrNull() ?: user.name
        binding.tvWelcomeGreeting.text = "Welcome, $firstName!"
        binding.tvWelcomeEmail.text = user.email.ifEmpty { "Authenticated User" }

        binding.ivActiveRoleIcon.setImageResource(role.iconRes)
        binding.tvActiveRoleTitle.setText(role.titleRes)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = RolePlaceholderFragment()
    }
}
