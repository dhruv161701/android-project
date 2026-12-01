package com.marwadiuniversity.projam.ui

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentTeamDeliverablesBinding
import com.marwadiuniversity.projam.model.DeliverableSubmissionStatus
import com.marwadiuniversity.projam.model.ProjectDeliverable
import com.marwadiuniversity.projam.model.ProjectDocument
import kotlinx.coroutines.launch

class TeamDeliverablesFragment : Fragment() {

    private var _binding: FragmentTeamDeliverablesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TeamDeliverablesViewModel by viewModels {
        TeamDeliverablesViewModel.Factory(requireContext())
    }

    private var teamId: String = ""
    private var projectId: String? = null
    private var isTeamLeader: Boolean = false

    private lateinit var deliverablesAdapter: TeamDeliverablesAdapter

    private var pendingUploadCallback: ((Uri, String, Long, ByteArray) -> Unit)? = null

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            handleSelectedFile(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        teamId = arguments?.getString(ARG_TEAM_ID) ?: ""
        projectId = arguments?.getString(ARG_PROJECT_ID)
        isTeamLeader = arguments?.getBoolean(ARG_IS_TEAM_LEADER, false) ?: false
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTeamDeliverablesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerView()
        observeUiState()

        if (teamId.isNotEmpty()) {
            viewModel.loadDeliverables(teamId)
        }
    }

    private fun setupToolbar() {
        binding.toolbarTeamDeliverables.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnRefreshTeamDeliverables.setOnClickListener {
            if (teamId.isNotEmpty()) {
                viewModel.loadDeliverables(teamId, silent = false)
            }
        }
    }

    private fun setupRecyclerView() {
        deliverablesAdapter = TeamDeliverablesAdapter(
            isTeamLeader = isTeamLeader,
            onHistoryClick = { deliverable -> showSubmissionHistoryDialog(deliverable) },
            onSubmitClick = { deliverable -> showSubmitDeliverableDialog(deliverable) }
        )
        binding.rvTeamDeliverables.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = deliverablesAdapter
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressDeliverables.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    deliverablesAdapter.submitList(state.deliverables)

                    binding.layoutEmptyDeliverables.visibility =
                        if (!state.isLoading && state.deliverables.isEmpty()) View.VISIBLE else View.GONE

                    // Update stats
                    val total = state.deliverables.size
                    var submitted = 0
                    var accepted = 0
                    state.deliverables.forEach { d ->
                        when (d.currentSubmissionStatus) {
                            DeliverableSubmissionStatus.ACCEPTED -> {
                                submitted++
                                accepted++
                            }
                            DeliverableSubmissionStatus.SUBMITTED,
                            DeliverableSubmissionStatus.UNDER_REVIEW,
                            DeliverableSubmissionStatus.REVISION_REQUESTED,
                            DeliverableSubmissionStatus.LATE -> {
                                submitted++
                            }
                            else -> {}
                        }
                    }
                    val pending = total - accepted

                    binding.tvStatTotalDeliverables.text = total.toString()
                    binding.tvStatSubmittedDeliverables.text = submitted.toString()
                    binding.tvStatAcceptedDeliverables.text = accepted.toString()
                    binding.tvStatPendingDeliverables.text = pending.toString()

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

    private fun handleSelectedFile(uri: Uri) {
        try {
            var fileName = "deliverable"
            var fileSize = 0L

            val cursor = requireContext().contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIdx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = it.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx != -1) fileName = it.getString(nameIdx)
                    if (sizeIdx != -1) fileSize = it.getLong(sizeIdx)
                }
            }

            val forbiddenExts = listOf(".exe", ".apk", ".bat", ".sh", ".cmd", ".msi", ".dll", ".bin")
            if (forbiddenExts.any { fileName.lowercase().endsWith(it) }) {
                Toast.makeText(requireContext(), "Executable files are not permitted for security reasons.", Toast.LENGTH_LONG).show()
                return
            }

            val bytes = requireContext().contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                Toast.makeText(requireContext(), "Unable to read file content.", Toast.LENGTH_SHORT).show()
                return
            }

            pendingUploadCallback?.invoke(uri, fileName, fileSize, bytes)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Error selecting file: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showSubmitDeliverableDialog(deliverable: ProjectDeliverable) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_submit_deliverable, null)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        val tvDeliverableName = dialogView.findViewById<TextView>(R.id.tv_dialog_deliverable_name)
        val tvInstructions = dialogView.findViewById<TextView>(R.id.tv_dialog_deliverable_instructions)
        val rgMode = dialogView.findViewById<RadioGroup>(R.id.rg_submission_source)
        val rbSelectExisting = dialogView.findViewById<RadioButton>(R.id.rb_select_existing_doc)
        val rbUploadNew = dialogView.findViewById<RadioButton>(R.id.rb_upload_new_doc)
        val layoutExisting = dialogView.findViewById<View>(R.id.layout_existing_doc_selection)
        val actvSelectDoc = dialogView.findViewById<AutoCompleteTextView>(R.id.actv_select_existing_doc)
        val tvSelectedDocInfo = dialogView.findViewById<TextView>(R.id.tv_selected_doc_info)
        val layoutNewDoc = dialogView.findViewById<View>(R.id.layout_new_doc_upload)
        val etNewTitle = dialogView.findViewById<TextInputEditText>(R.id.et_submit_new_doc_title)
        val tvNewFileInfo = dialogView.findViewById<TextView>(R.id.tv_submit_chosen_file_info)
        val btnBrowse = dialogView.findViewById<MaterialButton>(R.id.btn_submit_choose_file)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_cancel_submit_deliverable)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btn_confirm_submit_deliverable)
        val progress = dialogView.findViewById<View>(R.id.progress_submit_deliverable)

        tvDeliverableName.text = deliverable.title
        val formatsStr = deliverable.allowedFormats.joinToString(", ") { it.uppercase() }
        tvInstructions.text = "Due: ${deliverable.dueDate} • Formats: $formatsStr • Max ${deliverable.maxFileSizeMb} MB"

        // Setup existing documents
        val docs = viewModel.uiState.value.availableDocuments
        val matchingDocs = docs.filter { it.category.equals(deliverable.requiredCategory, ignoreCase = true) }
        val displayDocs = if (matchingDocs.isNotEmpty()) matchingDocs else docs

        var selectedExistingDoc: ProjectDocument? = displayDocs.firstOrNull()

        if (displayDocs.isNotEmpty()) {
            val docTitles = displayDocs.map { "${it.title} (v${it.currentVersionNumber})" }
            val docAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, docTitles)
            actvSelectDoc.setAdapter(docAdapter)
            actvSelectDoc.setText(docTitles.first(), false)
            selectedExistingDoc = displayDocs.first()
            tvSelectedDocInfo.visibility = View.VISIBLE
            tvSelectedDocInfo.text = "${selectedExistingDoc.fileName} • ${selectedExistingDoc.formattedFileSize} • ${selectedExistingDoc.fileType.uppercase()}"

            actvSelectDoc.setOnItemClickListener { _, _, position, _ ->
                selectedExistingDoc = displayDocs[position]
                tvSelectedDocInfo.visibility = View.VISIBLE
                tvSelectedDocInfo.text = "${selectedExistingDoc?.fileName} • ${selectedExistingDoc?.formattedFileSize} • ${selectedExistingDoc?.fileType?.uppercase()}"
            }
        } else {
            actvSelectDoc.setText("No existing documents in this category", false)
            rbUploadNew.isChecked = true
            layoutExisting.visibility = View.GONE
            layoutNewDoc.visibility = View.VISIBLE
        }

        // Toggle selection mode
        rgMode.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.rb_select_existing_doc) {
                layoutExisting.visibility = View.VISIBLE
                layoutNewDoc.visibility = View.GONE
            } else {
                layoutExisting.visibility = View.GONE
                layoutNewDoc.visibility = View.VISIBLE
            }
        }

        var newFileBytes: ByteArray? = null
        var newFileName: String? = null
        var newFileSize: Long = 0L

        btnBrowse.setOnClickListener {
            pendingUploadCallback = { _, fileName, fileSize, bytes ->
                newFileBytes = bytes
                newFileName = fileName
                newFileSize = fileSize
                tvNewFileInfo.text = "$fileName (${String.format(java.util.Locale.US, "%.2f MB", fileSize / (1024.0 * 1024.0))})"
                if (etNewTitle.text.isNullOrBlank()) {
                    etNewTitle.setText(fileName.substringBeforeLast("."))
                }
            }
            filePickerLauncher.launch("*/*")
        }

        btnCancel.setOnClickListener {
            pendingUploadCallback = null
            dialog.dismiss()
        }

        btnConfirm.setOnClickListener {
            if (rbSelectExisting.isChecked) {
                val doc = selectedExistingDoc
                if (doc == null || doc.id.isBlank()) {
                    Toast.makeText(requireContext(), "Please select an existing document or choose upload new", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val versionId = doc.currentVersionId ?: doc.versions.firstOrNull()?.id ?: ""
                progress.visibility = View.VISIBLE
                btnConfirm.isEnabled = false

                viewModel.submitDeliverable(
                    deliverableId = deliverable.id,
                    teamId = teamId,
                    projectId = projectId,
                    documentId = doc.id,
                    documentVersionId = versionId
                )
                dialog.dismiss()
            } else {
                val title = etNewTitle.text?.toString()?.trim() ?: ""
                if (title.isBlank()) {
                    Toast.makeText(requireContext(), "Please enter a document title", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val bytes = newFileBytes
                val fileName = newFileName
                if (bytes == null || fileName == null) {
                    Toast.makeText(requireContext(), "Please select a file to upload", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                // Check allowed formats
                val ext = fileName.substringAfterLast(".", "").lowercase()
                val allowed = deliverable.allowedFormats.map { it.lowercase() }
                if (allowed.isNotEmpty() && !allowed.contains(ext)) {
                    Toast.makeText(requireContext(), "File format .$ext is not allowed. Allowed: ${allowed.joinToString(", ")}", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }

                if (newFileSize > deliverable.maxFileSizeMb * 1024 * 1024) {
                    Toast.makeText(requireContext(), "File size exceeds deliverable limit (${deliverable.maxFileSizeMb} MB).", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }

                progress.visibility = View.VISIBLE
                btnConfirm.isEnabled = false

                viewModel.uploadAndSubmitDeliverable(
                    deliverableId = deliverable.id,
                    teamId = teamId,
                    projectId = projectId,
                    title = title,
                    category = deliverable.requiredCategory,
                    fileName = fileName,
                    fileSizeBytes = newFileSize,
                    fileType = ext,
                    fileBytes = bytes
                )
                pendingUploadCallback = null
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun showSubmissionHistoryDialog(deliverable: ProjectDeliverable) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_submission_history, null)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        val tvStatusBadge = dialogView.findViewById<TextView>(R.id.tv_history_status_badge)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_history_deliverable_title)
        val tvFileName = dialogView.findViewById<TextView>(R.id.tv_history_file_name)
        val tvSubmitter = dialogView.findViewById<TextView>(R.id.tv_history_submitter_info)
        val tvLateBadge = dialogView.findViewById<TextView>(R.id.tv_history_late_badge)
        val rvReviews = dialogView.findViewById<RecyclerView>(R.id.rv_submission_reviews)
        val tvNoReviews = dialogView.findViewById<TextView>(R.id.tv_no_reviews_yet)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btn_close_submission_history)

        tvTitle.text = deliverable.title
        val sub = deliverable.submission

        if (sub != null) {
            tvStatusBadge.text = deliverable.currentSubmissionStatus.displayName
            tvFileName.text = "${sub.fileName} (v${sub.versionNumber})"
            val submitterName = sub.submitterName ?: "Team Leader"
            tvSubmitter.text = "Submitted by $submitterName • ${sub.submittedAt}"
            tvLateBadge.visibility = if (sub.isLate) View.VISIBLE else View.GONE
        } else {
            tvStatusBadge.text = "NOT SUBMITTED"
            tvFileName.text = "No submission made yet"
            tvSubmitter.text = "Deadline: ${deliverable.dueDate}"
            tvLateBadge.visibility = View.GONE
        }

        val reviewsAdapter = SubmissionReviewsAdapter()
        rvReviews.layoutManager = LinearLayoutManager(requireContext())
        rvReviews.adapter = reviewsAdapter

        if (sub != null) {
            viewModel.loadSubmissionHistory(sub.id)
            viewLifecycleOwner.lifecycleScope.launch {
                viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    viewModel.uiState.collect { state ->
                        reviewsAdapter.submitList(state.submissionHistory)
                        tvNoReviews.visibility = if (state.submissionHistory.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
            }
        } else {
            tvNoReviews.visibility = View.VISIBLE
            tvNoReviews.text = "No submissions or reviews recorded for this deliverable."
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TEAM_ID = "arg_team_id"
        const val ARG_PROJECT_ID = "arg_project_id"
        const val ARG_IS_TEAM_LEADER = "arg_is_team_leader"

        fun newInstance(teamId: String, projectId: String? = null, isTeamLeader: Boolean = false): TeamDeliverablesFragment {
            return TeamDeliverablesFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TEAM_ID, teamId)
                    putString(ARG_PROJECT_ID, projectId)
                    putBoolean(ARG_IS_TEAM_LEADER, isTeamLeader)
                }
            }
        }
    }
}
