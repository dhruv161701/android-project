package com.marwadiuniversity.projam.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentGuideDeliverablesBinding
import com.marwadiuniversity.projam.model.ProjectSubmission
import kotlinx.coroutines.launch

class GuideDeliverablesFragment : Fragment() {

    private var _binding: FragmentGuideDeliverablesBinding? = null
    private val binding get() = _binding!!

    private var facultyId: String = ""

    private val viewModel: GuideDeliverablesViewModel by viewModels {
        GuideDeliverablesViewModel.Factory(requireContext(), facultyId)
    }

    private lateinit var submissionsAdapter: GuideSubmissionsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        facultyId = arguments?.getString(ARG_FACULTY_ID) ?: ""
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGuideDeliverablesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupFilters()
        setupRecyclerView()
        observeUiState()

        viewModel.loadSubmissions()
    }

    private fun setupToolbar() {
        binding.toolbarGuideDeliverables.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnRefreshGuideDeliverables.setOnClickListener {
            viewModel.loadSubmissions(silent = false)
        }
    }

    private fun setupFilters() {
        binding.chipGroupGuideFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when (checkedIds.firstOrNull()) {
                R.id.chip_guide_pending -> "submitted"
                R.id.chip_guide_under_review -> "under_review"
                R.id.chip_guide_revision -> "revision_requested"
                R.id.chip_guide_accepted -> "accepted"
                R.id.chip_guide_late -> "late"
                else -> null
            }
            viewModel.setStatusFilter(filter)
        }
    }

    private fun setupRecyclerView() {
        submissionsAdapter = GuideSubmissionsAdapter { submission ->
            showReviewSubmissionDialog(submission)
        }
        binding.rvGuideSubmissions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = submissionsAdapter
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressGuideSubmissions.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    submissionsAdapter.submitList(state.filteredSubmissions)

                    binding.layoutEmptyGuideSubmissions.visibility =
                        if (!state.isLoading && state.filteredSubmissions.isEmpty()) View.VISIBLE else View.GONE

                    state.actionSuccessMessage?.let { msg ->
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                        viewModel.clearMessages()
                    }

                    state.errorMessage?.let { err ->
                        Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
                        viewModel.clearMessages()
                    }
                }
            }
        }
    }

    private fun showReviewSubmissionDialog(submission: ProjectSubmission) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_review_submission, null)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        val tvTeam = dialogView.findViewById<TextView>(R.id.tv_review_dialog_team)
        val tvDeliverable = dialogView.findViewById<TextView>(R.id.tv_review_dialog_deliverable)
        val tvFileInfo = dialogView.findViewById<TextView>(R.id.tv_review_dialog_file_info)
        val tvSubmitter = dialogView.findViewById<TextView>(R.id.tv_review_dialog_submitter)
        val btnDownload = dialogView.findViewById<MaterialButton>(R.id.btn_review_download_file)
        val rgAction = dialogView.findViewById<RadioGroup>(R.id.rg_review_action)
        val rbAccept = dialogView.findViewById<RadioButton>(R.id.rb_action_accept)
        val rbRevision = dialogView.findViewById<RadioButton>(R.id.rb_action_revision)
        val rbReject = dialogView.findViewById<RadioButton>(R.id.rb_action_reject)
        val rbUnderReview = dialogView.findViewById<RadioButton>(R.id.rb_action_under_review)
        val etFeedback = dialogView.findViewById<TextInputEditText>(R.id.et_review_feedback)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_cancel_review)
        val btnSubmit = dialogView.findViewById<MaterialButton>(R.id.btn_confirm_review)
        val progress = dialogView.findViewById<View>(R.id.progress_review_submission)

        val team = submission.teamName ?: "Team"
        val project = if (!submission.projectTitle.isNullOrBlank()) " • ${submission.projectTitle}" else ""
        tvTeam.text = "$team$project"
        tvDeliverable.text = submission.deliverableTitle

        val sizeMb = submission.fileSizeBytes / (1024.0 * 1024.0)
        tvFileInfo.text = "${submission.fileName} (v${submission.versionNumber}) • ${String.format(java.util.Locale.US, "%.2f MB", sizeMb)}"

        val subName = submission.submitterName ?: "Team Leader"
        val lateText = if (submission.isLate) " • ⚠️ Late" else ""
        tvSubmitter.text = "Submitted by $subName • ${submission.submittedAt}$lateText"

        if (!submission.currentReviewFeedback.isNullOrBlank()) {
            etFeedback.setText(submission.currentReviewFeedback)
        }

        when (submission.status.lowercase()) {
            "accepted" -> rbAccept.isChecked = true
            "revision_requested" -> rbRevision.isChecked = true
            "reject", "rejected" -> rbReject.isChecked = true
            "under_review" -> rbUnderReview.isChecked = true
            else -> rbAccept.isChecked = true
        }

        btnDownload.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val url = viewModel.getSignedUrl(submission.storagePath)
                if (!url.isNullOrBlank()) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        startActivity(Intent.createChooser(intent, "Open submitted file"))
                    } catch (_: Exception) {
                        Toast.makeText(requireContext(), "No application found to open file", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(requireContext(), "Failed to generate download URL", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSubmit.setOnClickListener {
            val action = when {
                rbAccept.isChecked -> "accept"
                rbRevision.isChecked -> "request_revision"
                rbReject.isChecked -> "reject"
                rbUnderReview.isChecked -> "mark_under_review"
                else -> "accept"
            }

            val feedback = etFeedback.text?.toString()?.trim()

            if ((action == "request_revision" || action == "reject") && feedback.isNullOrBlank()) {
                Toast.makeText(requireContext(), "Please provide feedback explaining the revision or rejection reasons.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            progress.visibility = View.VISIBLE
            btnSubmit.isEnabled = false

            viewModel.reviewSubmission(
                submissionId = submission.id,
                action = action,
                feedback = feedback
            )
            dialog.dismiss()
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_FACULTY_ID = "arg_faculty_id"

        fun newInstance(facultyId: String): GuideDeliverablesFragment {
            return GuideDeliverablesFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_FACULTY_ID, facultyId)
                }
            }
        }
    }
}
