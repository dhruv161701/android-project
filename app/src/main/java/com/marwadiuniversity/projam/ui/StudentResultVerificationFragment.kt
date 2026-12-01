package com.marwadiuniversity.projam.ui

import android.app.Dialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentStudentResultVerificationBinding
import com.marwadiuniversity.projam.model.StudentVerificationDetail
import com.marwadiuniversity.projam.model.StudentVerificationItem
import kotlinx.coroutines.launch

class StudentResultVerificationFragment : Fragment() {

    private var _binding: FragmentStudentResultVerificationBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val roundId: String by lazy {
        arguments?.getString(ARG_ROUND_ID) ?: ""
    }

    private val roundName: String by lazy {
        arguments?.getString(ARG_ROUND_NAME) ?: ""
    }

    private val viewModel: StudentResultVerificationViewModel by viewModels {
        StudentResultVerificationViewModel.Factory(requireContext(), roundId, roundName)
    }

    private lateinit var adapter: StudentVerificationAdapter
    private var detailDialog: Dialog? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStudentResultVerificationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerView()
        setupListeners()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.title = "Verification: $roundName"
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnToolbarRefresh.setOnClickListener {
            viewModel.loadStudents()
        }
    }

    private fun setupRecyclerView() {
        adapter = StudentVerificationAdapter { student ->
            viewModel.loadStudentDetail(student.studentId)
        }
        binding.rvStudentVerifications.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@StudentResultVerificationFragment.adapter
        }
    }

    private fun setupListeners() {
        binding.chipGroupVerificationFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            val discrepanciesOnly = checkedIds.contains(R.id.chip_discrepancies_only)
            viewModel.toggleDiscrepanciesOnly(discrepanciesOnly)
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.setSearchQuery(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnBottomFinalize.setOnClickListener {
            confirmFinalize()
        }

        binding.btnBottomPublish.setOnClickListener {
            confirmPublish()
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: StudentResultVerificationUiState) {
        when (state) {
            is StudentResultVerificationUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.layoutEmptyState.visibility = View.GONE
                binding.tvErrorBanner.visibility = View.GONE
                binding.tvSuccessBanner.visibility = View.GONE
            }
            is StudentResultVerificationUiState.Success -> {
                binding.progressBar.visibility = if (state.isRefreshing || state.isLoadingDetail) View.VISIBLE else View.GONE

                // Render banner messages
                if (!state.actionSuccessMessage.isNullOrBlank()) {
                    binding.tvSuccessBanner.text = state.actionSuccessMessage
                    binding.tvSuccessBanner.visibility = View.VISIBLE
                } else {
                    binding.tvSuccessBanner.visibility = View.GONE
                }

                if (!state.actionErrorMessage.isNullOrBlank()) {
                    binding.tvErrorBanner.text = state.actionErrorMessage
                    binding.tvErrorBanner.visibility = View.VISIBLE
                } else {
                    binding.tvErrorBanner.visibility = View.GONE
                }

                val filtered = state.filteredStudents
                adapter.submitList(filtered)

                if (filtered.isEmpty()) {
                    binding.layoutEmptyState.visibility = View.VISIBLE
                } else {
                    binding.layoutEmptyState.visibility = View.GONE
                }

                // Show detail dialog if selected
                if (state.selectedStudentDetail != null) {
                    showDetailDialog(state.selectedStudentDetail)
                } else {
                    detailDialog?.dismiss()
                    detailDialog = null
                }
            }
            is StudentResultVerificationUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                binding.tvErrorBanner.text = state.message
                binding.tvErrorBanner.visibility = View.VISIBLE
                binding.tvSuccessBanner.visibility = View.GONE
            }
        }
    }

    private fun showDetailDialog(detail: StudentVerificationDetail) {
        if (detailDialog?.isShowing == true) return

        val dialog = Dialog(requireContext(), android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_student_verification_detail, null)
        dialog.setContentView(dialogView)

        val tvName: TextView = dialogView.findViewById(R.id.tv_dialog_student_name)
        val tvTeamProject: TextView = dialogView.findViewById(R.id.tv_dialog_team_project)
        val tvOverallScore: TextView = dialogView.findViewById(R.id.tv_dialog_overall_score)
        val tvScoreSpread: TextView = dialogView.findViewById(R.id.tv_dialog_score_spread)
        val btnClose: ImageButton = dialogView.findViewById(R.id.btn_dialog_close)
        val btnDismiss: MaterialButton = dialogView.findViewById(R.id.btn_dialog_dismiss)
        val containerCriteria: LinearLayout = dialogView.findViewById(R.id.container_criteria_averages)
        val containerReviewers: LinearLayout = dialogView.findViewById(R.id.container_reviewer_submissions)

        tvName.text = detail.studentName
        val project = detail.projectTitle ?: "Project"
        tvTeamProject.text = "${detail.teamName} • $project"
        tvOverallScore.text = String.format("%.1f / %.0f", detail.averageScore, detail.maxPossibleMarks)

        tvScoreSpread.text = String.format("%.1f pts", detail.scoreSpread)

        // Populate criteria averages
        containerCriteria.removeAllViews()
        detail.criteriaAverages.forEach { crit ->
            val row = LayoutInflater.from(requireContext())
                .inflate(android.R.layout.simple_list_item_2, containerCriteria, false)
            val text1: TextView = row.findViewById(android.R.id.text1)
            val text2: TextView = row.findViewById(android.R.id.text2)
            text1.text = "${crit.criterionName}: ${crit.averageMarks} / ${crit.maxMarks}"
            text1.textSize = 13f
            text2.text = crit.description ?: ""
            text2.textSize = 11f
            containerCriteria.addView(row)
        }

        // Populate reviewer submissions
        containerReviewers.removeAllViews()
        detail.reviewerEvaluations.forEach { rev ->
            val card = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_monitoring_reviewer_card, containerReviewers, false)
            val tvRevName: TextView = card.findViewById(R.id.tv_reviewer_name)
            val tvRevStatus: TextView = card.findViewById(R.id.tv_reviewer_status_badge)
            val tvRevEmail: TextView = card.findViewById(R.id.tv_reviewer_email)
            val tvAssigned: TextView = card.findViewById(R.id.tv_assigned_teams_count)
            val tvSub: TextView = card.findViewById(R.id.tv_reviewer_submitted)
            val tvDraft: TextView = card.findViewById(R.id.tv_reviewer_drafts)
            val tvPending: TextView = card.findViewById(R.id.tv_reviewer_pending)

            tvRevName.text = rev.reviewerName
            tvRevStatus.text = String.format("%.1f / %.0f", rev.totalObtainedMarks, rev.maxPossibleMarks)
            tvRevEmail.text = rev.reviewerEmail ?: ""
            tvAssigned.text = "Comments: ${rev.comments ?: "No remarks"}"

            val marksSummary = rev.marks.joinToString(" • ") { "${it.criterionName}: ${it.marksObtained}/${it.maxMarks}" }
            tvSub.text = marksSummary
            tvDraft.visibility = View.GONE
            tvPending.visibility = View.GONE

            containerReviewers.addView(card)
        }

        val dismissAction = View.OnClickListener {
            dialog.dismiss()
            viewModel.dismissDetailDialog()
        }
        btnClose.setOnClickListener(dismissAction)
        btnDismiss.setOnClickListener(dismissAction)
        dialog.setOnDismissListener {
            viewModel.dismissDetailDialog()
        }

        detailDialog = dialog
        dialog.show()
    }

    private fun confirmFinalize() {
        AlertDialog.Builder(requireContext())
            .setTitle("Finalize Review Results")
            .setMessage("Are you sure you want to finalize results for this review round? All calculated marks will be frozen into immutable result snapshots.")
            .setPositiveButton("Finalize") { _, _ ->
                val hodUser = (authViewModel.uiState.value as? AuthUiState.HodPanel)?.user
                viewModel.finalizeResults(hodUser?.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmPublish() {
        AlertDialog.Builder(requireContext())
            .setTitle("Publish Results Officially")
            .setMessage("Are you sure you want to publish verified review results to students? Students will only be able to view their own final results and criterion averages.")
            .setPositiveButton("Publish Officially") { _, _ ->
                val hodUser = (authViewModel.uiState.value as? AuthUiState.HodPanel)?.user
                viewModel.publishResults(hodUser?.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        detailDialog?.dismiss()
        detailDialog = null
        _binding = null
    }

    companion object {
        private const val ARG_ROUND_ID = "arg_round_id"
        private const val ARG_ROUND_NAME = "arg_round_name"

        fun newInstance(roundId: String, roundName: String): StudentResultVerificationFragment {
            return StudentResultVerificationFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_ROUND_ID, roundId)
                    putString(ARG_ROUND_NAME, roundName)
                }
            }
        }
    }
}
