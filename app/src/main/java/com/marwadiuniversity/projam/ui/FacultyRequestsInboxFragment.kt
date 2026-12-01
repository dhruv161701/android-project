package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import coil.transform.CircleCropTransformation
import com.google.android.material.textfield.TextInputEditText
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentFacultyRequestsInboxBinding
import com.marwadiuniversity.projam.model.GuideRequest
import kotlinx.coroutines.launch

class FacultyRequestsInboxFragment : Fragment() {

    private var _binding: FragmentFacultyRequestsInboxBinding? = null
    private val binding get() = _binding!!

    private val viewModel: FacultyViewModel by viewModels {
        FacultyViewModel.Factory(requireContext())
    }

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private lateinit var requestsAdapter: GuideRequestsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFacultyRequestsInboxBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        observeViewModel()
        loadFacultyHeader()
    }

    private fun setupRecyclerView() {
        requestsAdapter = GuideRequestsAdapter(
            onAcceptClicked = { request ->
                showAcceptConfirmationDialog(request)
            },
            onRejectClicked = { request ->
                showRejectRemarksDialog(request)
            },
            onRequestDetailsClicked = { request ->
                showDetailsDialog(request)
            }
        )

        binding.rvFacultyRequests.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = requestsAdapter
        }
    }

    private fun setupListeners() {
        binding.btnBackFacultyInbox.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnFacultyLogout.setOnClickListener {
            showSignOutDialog()
        }

        binding.chipTabPending.setOnClickListener {
            viewModel.selectTab(GuideRequestTab.PENDING)
        }
        binding.chipTabAccepted.setOnClickListener {
            viewModel.selectTab(GuideRequestTab.ACCEPTED)
        }
        binding.chipTabRejected.setOnClickListener {
            viewModel.selectTab(GuideRequestTab.REJECTED)
        }
    }

    private fun loadFacultyHeader() {
        val user = viewModel.getCurrentFacultyProfile()
        if (user != null) {
            binding.tvFacultyInboxName.text = "Welcome, ${user.name.ifEmpty { "Faculty Mentor" }}"
            binding.tvFacultyInboxDept.text = user.email.ifEmpty { "Project Guide" }

            if (!user.avatarUrl.isNullOrBlank()) {
                binding.ivFacultyInboxAvatar.load(user.avatarUrl) {
                    crossfade(true)
                    transformations(CircleCropTransformation())
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                }
            } else {
                binding.ivFacultyInboxAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderUiState(state)
                }
            }
        }
    }

    private fun renderUiState(state: FacultyRequestsUiState) {
        val context = requireContext()

        binding.progressRequestsInbox.visibility = if (state.isLoading || state.isProcessingAction) {
            View.VISIBLE
        } else {
            View.GONE
        }

        binding.chipTabPending.text = "Pending (${state.pendingCount})"
        binding.chipTabAccepted.text = "Accepted (${state.acceptedCount})"
        binding.chipTabRejected.text = "Rejected (${state.rejectedCount})"

        when (state.selectedTab) {
            GuideRequestTab.PENDING -> binding.chipTabPending.isChecked = true
            GuideRequestTab.ACCEPTED -> binding.chipTabAccepted.isChecked = true
            GuideRequestTab.REJECTED -> binding.chipTabRejected.isChecked = true
        }

        requestsAdapter.submitList(state.displayedRequests)

        if (!state.isLoading && state.displayedRequests.isEmpty()) {
            binding.layoutRequestsEmpty.visibility = View.VISIBLE
            binding.rvFacultyRequests.visibility = View.GONE
            binding.tvEmptyRequestsTitle.text = when (state.selectedTab) {
                GuideRequestTab.PENDING -> "No Pending Requests"
                GuideRequestTab.ACCEPTED -> "No Accepted Teams"
                GuideRequestTab.REJECTED -> "No Rejected Applications"
            }
        } else {
            binding.layoutRequestsEmpty.visibility = View.GONE
            binding.rvFacultyRequests.visibility = View.VISIBLE
        }

        state.actionSuccessMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearMessages()
        }

        state.errorMessage?.let { err ->
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            viewModel.clearMessages()
        }
    }

    private fun showAcceptConfirmationDialog(request: GuideRequest) {
        AlertDialog.Builder(requireContext())
            .setTitle("Accept Guide Request")
            .setMessage("Do you want to accept the guide request for '${request.teamName}'?\n\nProject: ${request.projectTitle}\nLeader: ${request.leaderName}\n\nThis will assign you as their official project mentor.")
            .setPositiveButton("Accept") { _, _ ->
                viewModel.acceptRequest(request)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRejectRemarksDialog(request: GuideRequest) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_reject_remarks, null)
        val etRemarks = dialogView.findViewById<TextInputEditText>(R.id.et_rejection_remarks)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        dialogView.findViewById<View>(R.id.btn_cancel_rejection).setOnClickListener {
            dialog.dismiss()
        }

        dialogView.findViewById<View>(R.id.btn_confirm_rejection).setOnClickListener {
            val remarks = etRemarks.text?.toString()?.trim()
            dialog.dismiss()
            viewModel.rejectRequest(request, remarks)
        }

        dialog.show()
    }

    private fun showDetailsDialog(request: GuideRequest) {
        val dialog = GuideRequestDetailsDialogFragment.newInstance(
            request = request,
            isFaculty = true,
            isLeader = false
        )
        dialog.onAcceptClicked = { req ->
            showAcceptConfirmationDialog(req)
        }
        dialog.onRejectClicked = { req ->
            showRejectRemarksDialog(req)
        }
        dialog.show(parentFragmentManager, "guide_request_details")
    }

    private fun showSignOutDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle("Sign Out")
            .setMessage("Are you sure you want to sign out from Projam?")
            .setPositiveButton("Sign Out") { _, _ ->
                authViewModel.signOut()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): FacultyRequestsInboxFragment = FacultyRequestsInboxFragment()
    }
}
