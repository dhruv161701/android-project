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
import com.marwadiuniversity.projam.databinding.FragmentWelcomeBinding
import kotlinx.coroutines.launch

class WelcomeFragment : Fragment() {

    private var _binding: FragmentWelcomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWelcomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnGoogleSignin.setOnClickListener {
            viewModel.startGoogleSignIn()
        }

        binding.btnAboutUs.setOnClickListener {
            startActivity(android.content.Intent(requireContext(), AboutUsActivity::class.java))
        }

        binding.btnDismissError.setOnClickListener {
            viewModel.dismissError()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: AuthUiState) {
        when (state) {
            is AuthUiState.Unauthenticated -> {
                binding.btnGoogleSignin.isEnabled = !state.isLoading
                binding.layoutLoading.isVisible = state.isLoading

                if (!state.errorMessage.isNullOrBlank()) {
                    binding.layoutErrorBanner.isVisible = true
                    binding.tvErrorMessage.text = state.errorMessage
                } else {
                    binding.layoutErrorBanner.isVisible = false
                }
            }
            AuthUiState.Initializing -> {
                binding.btnGoogleSignin.isEnabled = false
                binding.layoutLoading.isVisible = true
                binding.layoutErrorBanner.isVisible = false
            }
            else -> {
                // Handled by MainActivity navigation
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = WelcomeFragment()
    }
}
