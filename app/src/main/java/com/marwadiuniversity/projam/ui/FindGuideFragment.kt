package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentFindGuideBinding
import com.marwadiuniversity.projam.model.FacultyMember
import com.marwadiuniversity.projam.model.GuideRequestStatus
import kotlinx.coroutines.launch

class FindGuideFragment : Fragment() {

    private var _binding: FragmentFindGuideBinding? = null
    private val binding get() = _binding!!

    private val viewModel: GuideViewModel by activityViewModels {
        GuideViewModel.Factory(requireContext())
    }

    private lateinit var facultyAdapter: FacultyAdapter
    private var teamId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        teamId = arguments?.getString(ARG_TEAM_ID).orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFindGuideBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        observeViewModel()

        if (teamId.isNotBlank()) {
            viewModel.loadGuideDiscovery(teamId)
        }
    }

    private fun setupRecyclerView() {
        facultyAdapter = FacultyAdapter(
            onRequestClicked = { faculty ->
                showSendRequestConfirmationDialog(faculty)
            },
            onFacultyClicked = { faculty ->
                showFacultyInfoDialog(faculty)
            }
        )

        binding.rvFacultyList.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = facultyAdapter
        }
    }

    private fun setupListeners() {
        binding.btnBackFindGuide.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnCancelRequestHeader.setOnClickListener {
            showCancelRequestConfirmationDialog()
        }

        binding.etSearchFaculty.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.searchFaculty(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.chipGroupDepartments.setOnCheckedStateChangeListener { group, checkedIds ->
            if (checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val checkedId = checkedIds.first()
            val chip = group.findViewById<Chip>(checkedId)
            val deptName = chip?.text?.toString()
            viewModel.filterByDepartment(deptName)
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

    private fun renderUiState(state: GuideUiState) {
        val context = requireContext()

        binding.progressFindGuide.visibility = if (state.isLoading || state.isSubmittingRequest || state.isCancellingRequest) {
            View.VISIBLE
        } else {
            View.GONE
        }

        facultyAdapter.teamGuideStatus = state.teamGuideStatus
        facultyAdapter.submitList(state.facultyList)

        // Empty state visibility
        if (!state.isLoading && state.facultyList.isEmpty()) {
            binding.layoutFacultyEmpty.visibility = View.VISIBLE
            binding.rvFacultyList.visibility = View.GONE
        } else {
            binding.layoutFacultyEmpty.visibility = View.GONE
            binding.rvFacultyList.visibility = View.VISIBLE
        }

        // Render current Guide Status Card
        val guideStatus = state.teamGuideStatus
        val assignedGuide = guideStatus?.assignedGuide
        val activeReq = guideStatus?.activeRequest

        when {
            guideStatus?.hasAssignedGuide == true && assignedGuide != null -> {
                binding.cardCurrentGuideStatus.visibility = View.VISIBLE
                binding.tvStatusTitle.text = "Guide Assigned: ${assignedGuide.fullName}"
                binding.tvStatusTitle.setTextColor(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                binding.tvStatusDetail.text = "${assignedGuide.designation} • ${assignedGuide.department}\n${assignedGuide.cabinLocation.orEmpty()}"
                binding.ivStatusIcon.setImageResource(R.drawable.ic_check_circle)
                binding.ivStatusIcon.setColorFilter(ContextCompat.getColor(context, R.color.secondary_deep_olive))
                binding.btnCancelRequestHeader.visibility = View.GONE
            }
            guideStatus?.hasPendingRequest == true && activeReq != null -> {
                binding.cardCurrentGuideStatus.visibility = View.VISIBLE
                binding.tvStatusTitle.text = "Guide Request Pending"
                binding.tvStatusTitle.setTextColor(ContextCompat.getColor(context, R.color.warning))
                binding.tvStatusDetail.text = "Requested ${activeReq.facultyName} (${activeReq.facultyDepartment}). Awaiting mentor response."
                binding.ivStatusIcon.setImageResource(R.drawable.ic_role_guide)
                binding.ivStatusIcon.setColorFilter(ContextCompat.getColor(context, R.color.warning))
                binding.btnCancelRequestHeader.visibility = if (guideStatus.isLeader) View.VISIBLE else View.GONE
            }
            activeReq?.status == GuideRequestStatus.REJECTED -> {
                binding.cardCurrentGuideStatus.visibility = View.VISIBLE
                binding.tvStatusTitle.text = "Previous Request Rejected"
                binding.tvStatusTitle.setTextColor(ContextCompat.getColor(context, R.color.error))
                val remarks = if (!activeReq.rejectionRemarks.isNullOrBlank()) {
                    "Remarks: ${activeReq.rejectionRemarks}"
                } else {
                    "Request was not accepted. You may request another mentor."
                }
                binding.tvStatusDetail.text = "${activeReq.facultyName} • $remarks"
                binding.ivStatusIcon.setImageResource(R.drawable.ic_cancel)
                binding.ivStatusIcon.setColorFilter(ContextCompat.getColor(context, R.color.error))
                binding.btnCancelRequestHeader.visibility = View.GONE
            }
            else -> {
                binding.cardCurrentGuideStatus.visibility = View.VISIBLE
                binding.tvStatusTitle.text = "No Guide Assigned"
                binding.tvStatusTitle.setTextColor(ContextCompat.getColor(context, R.color.primary_text))
                binding.tvStatusDetail.text = "Discover and request an eligible faculty mentor to guide your project."
                binding.ivStatusIcon.setImageResource(R.drawable.ic_role_guide)
                binding.ivStatusIcon.setColorFilter(ContextCompat.getColor(context, R.color.primary_warm_saffron))
                binding.btnCancelRequestHeader.visibility = View.GONE
            }
        }

        // Handle success message
        state.actionSuccessMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearMessages()
        }

        // Handle error message
        state.errorMessage?.let { err ->
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            viewModel.clearMessages()
        }
    }

    private fun showSendRequestConfirmationDialog(faculty: FacultyMember) {
        AlertDialog.Builder(requireContext())
            .setTitle("Send Guide Request")
            .setMessage("Do you want to send a project guide request to ${faculty.fullName} (${faculty.department})?")
            .setPositiveButton("Send Request") { _, _ ->
                viewModel.sendGuideRequest(faculty)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCancelRequestConfirmationDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle("Cancel Guide Request")
            .setMessage("Are you sure you want to cancel the pending guide request? You can send a request to another faculty mentor afterwards.")
            .setPositiveButton("Yes, Cancel") { _, _ ->
                viewModel.cancelPendingRequest()
            }
            .setNegativeButton("Back", null)
            .show()
    }

    private fun showFacultyInfoDialog(faculty: FacultyMember) {
        val maxStr = faculty.maxTeams?.toString() ?: "No limit"
        val info = "Department: ${faculty.department}\n" +
                "Designation: ${faculty.designation}\n" +
                "Email: ${faculty.email}\n" +
                "Cabin: ${faculty.cabinLocation ?: "N/A"}\n" +
                "Current Teams: ${faculty.activeTeamsCount}/$maxStr\n" +
                "Availability: ${if (faculty.canTakeMoreTeams) "Available" else "At Full Capacity"}"

        AlertDialog.Builder(requireContext())
            .setTitle(faculty.fullName)
            .setMessage(info)
            .setPositiveButton("Close", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_TEAM_ID = "arg_team_id"

        fun newInstance(teamId: String): FindGuideFragment {
            return FindGuideFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TEAM_ID, teamId)
                }
            }
        }
    }
}
