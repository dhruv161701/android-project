package com.marwadiuniversity.projam.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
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
import com.marwadiuniversity.projam.databinding.FragmentProjectDocumentsBinding
import com.marwadiuniversity.projam.model.DocumentCategory
import com.marwadiuniversity.projam.model.ProjectDocument
import kotlinx.coroutines.launch

class ProjectDocumentsFragment : Fragment() {

    private var _binding: FragmentProjectDocumentsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProjectDocumentsViewModel by viewModels {
        ProjectDocumentsViewModel.Factory(requireContext())
    }

    private var teamId: String = ""
    private var projectId: String? = null
    private var isTeamLeader: Boolean = false

    private lateinit var documentsAdapter: ProjectDocumentsAdapter

    // File picker state for new upload or new version upload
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
        _binding = FragmentProjectDocumentsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupCategoryChips()
        setupSearch()
        setupRecyclerView()
        observeUiState()

        binding.fabUploadDocument.setOnClickListener {
            showUploadDocumentDialog()
        }

        if (teamId.isNotEmpty()) {
            viewModel.loadDocuments(teamId)
        }
    }

    private fun setupToolbar() {
        binding.toolbarDocuments.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnRefreshDocuments.setOnClickListener {
            if (teamId.isNotEmpty()) {
                viewModel.loadDocuments(teamId, silent = false)
            }
        }
    }

    private fun setupCategoryChips() {
        binding.chipGroupDocCategories.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when (checkedIds.firstOrNull()) {
                R.id.chip_cat_proposal -> "project_proposal"
                R.id.chip_cat_srs -> "srs"
                R.id.chip_cat_design -> "system_design"
                R.id.chip_cat_report -> "project_report"
                R.id.chip_cat_research -> "research_paper"
                R.id.chip_cat_presentation -> "presentation"
                R.id.chip_cat_source_code -> "source_code_archive"
                R.id.chip_cat_other -> "other"
                else -> null
            }
            viewModel.selectCategory(filter)
        }
    }

    private fun setupSearch() {
        binding.etSearchDocs.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.searchDocuments(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupRecyclerView() {
        documentsAdapter = ProjectDocumentsAdapter { doc ->
            showDocumentDetailsDialog(doc)
        }
        binding.rvDocuments.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = documentsAdapter
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressDocuments.visibility = if (state.isLoading || state.isActionLoading) View.VISIBLE else View.GONE
                    documentsAdapter.submitList(state.filteredDocuments)

                    binding.layoutEmptyDocuments.visibility =
                        if (!state.isLoading && !state.isActionLoading && state.filteredDocuments.isEmpty()) View.VISIBLE else View.GONE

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
            var fileName = "document"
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

            // Security check: reject executable files
            val forbiddenExts = listOf(".exe", ".apk", ".bat", ".sh", ".cmd", ".msi", ".dll", ".bin")
            if (forbiddenExts.any { fileName.lowercase().endsWith(it) }) {
                Toast.makeText(requireContext(), "Executable files are not permitted for security reasons.", Toast.LENGTH_LONG).show()
                return
            }

            if (fileSize > 10 * 1024 * 1024) {
                Toast.makeText(requireContext(), "File size exceeds the 10 MB maximum limit.", Toast.LENGTH_LONG).show()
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

    private fun showUploadDocumentDialog() {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_upload_document, null)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        val etTitle = dialogView.findViewById<TextInputEditText>(R.id.et_upload_doc_title)
        val actvCategory = dialogView.findViewById<AutoCompleteTextView>(R.id.actv_upload_doc_category)
        val etDesc = dialogView.findViewById<TextInputEditText>(R.id.et_upload_doc_description)
        val tvFileName = dialogView.findViewById<android.widget.TextView>(R.id.tv_chosen_file_name)
        val tvFileInfo = dialogView.findViewById<android.widget.TextView>(R.id.tv_chosen_file_info)
        val btnChoose = dialogView.findViewById<MaterialButton>(R.id.btn_choose_file)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_cancel_upload)
        val btnSubmit = dialogView.findViewById<MaterialButton>(R.id.btn_submit_upload)
        val progress = dialogView.findViewById<View>(R.id.progress_upload_doc)

        // Setup Category dropdown
        val categories = DocumentCategory.entries
        val catAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, categories.map { it.displayName })
        actvCategory.setAdapter(catAdapter)
        actvCategory.setText(categories.first().displayName, false)

        var selectedBytes: ByteArray? = null
        var selectedFileName: String? = null
        var selectedFileSize: Long = 0L

        btnChoose.setOnClickListener {
            pendingUploadCallback = { _, fileName, fileSize, bytes ->
                selectedBytes = bytes
                selectedFileName = fileName
                selectedFileSize = fileSize
                tvFileName.text = fileName
                val mb = fileSize / (1024.0 * 1024.0)
                tvFileInfo.text = String.format(java.util.Locale.US, "%.2f MB", mb)
                if (etTitle.text.isNullOrBlank()) {
                    etTitle.setText(fileName.substringBeforeLast("."))
                }
            }
            filePickerLauncher.launch("*/*")
        }

        btnCancel.setOnClickListener {
            pendingUploadCallback = null
            dialog.dismiss()
        }

        btnSubmit.setOnClickListener {
            val title = etTitle.text?.toString()?.trim() ?: ""
            if (title.isBlank()) {
                Toast.makeText(requireContext(), "Please enter a document title", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val bytes = selectedBytes
            val fileName = selectedFileName
            if (bytes == null || fileName == null) {
                Toast.makeText(requireContext(), "Please select a file to upload", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val chosenCatName = actvCategory.text.toString()
            val category = categories.find { it.displayName == chosenCatName } ?: DocumentCategory.OTHER

            progress.visibility = View.VISIBLE
            btnSubmit.isEnabled = false

            val ext = fileName.substringAfterLast(".", "pdf")

            viewModel.uploadDocument(
                teamId = teamId,
                projectId = projectId,
                title = title,
                category = category.technicalName,
                description = etDesc.text?.toString()?.trim()?.takeIf { it.isNotEmpty() },
                fileName = fileName,
                fileSizeBytes = selectedFileSize,
                fileType = ext,
                fileBytes = bytes
            )
            pendingUploadCallback = null
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showDocumentDetailsDialog(doc: ProjectDocument) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_document_details, null)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        val tvCategoryBadge = dialogView.findViewById<android.widget.TextView>(R.id.tv_detail_category_badge)
        val tvVersionBadge = dialogView.findViewById<android.widget.TextView>(R.id.tv_detail_version_badge)
        val tvTitle = dialogView.findViewById<android.widget.TextView>(R.id.tv_detail_doc_title)
        val tvDesc = dialogView.findViewById<android.widget.TextView>(R.id.tv_detail_doc_desc)
        val tvFileName = dialogView.findViewById<android.widget.TextView>(R.id.tv_detail_file_name)
        val tvMeta = dialogView.findViewById<android.widget.TextView>(R.id.tv_detail_file_meta)
        val btnPreview = dialogView.findViewById<MaterialButton>(R.id.btn_doc_preview)
        val btnDownload = dialogView.findViewById<MaterialButton>(R.id.btn_doc_download)
        val rvVersions = dialogView.findViewById<RecyclerView>(R.id.rv_document_versions)
        val btnNewVersion = dialogView.findViewById<MaterialButton>(R.id.btn_doc_new_version)
        val btnDelete = dialogView.findViewById<MaterialButton>(R.id.btn_doc_delete)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btn_close_doc_details)

        tvCategoryBadge.text = doc.categoryEnum.displayName
        tvVersionBadge.text = "v${doc.currentVersionNumber}"
        tvTitle.text = doc.title
        tvDesc.text = doc.description ?: "No description provided."
        tvFileName.text = doc.fileName

        val creator = if (!doc.creatorName.isNullOrBlank()) " • Uploaded by ${doc.creatorName}" else ""
        tvMeta.text = "${doc.formattedFileSize}$creator • ${doc.createdAt}"

        // PDF Preview button
        btnPreview.visibility = if (doc.fileType.equals("pdf", ignoreCase = true)) View.VISIBLE else View.GONE
        btnPreview.setOnClickListener {
            openFileUrl(doc.storagePath)
        }

        btnDownload.setOnClickListener {
            openFileUrl(doc.storagePath)
        }

        // Versions adapter
        val versionsAdapter = ProjectDocumentVersionsAdapter { version ->
            openFileUrl(version.storagePath)
        }
        rvVersions.layoutManager = LinearLayoutManager(requireContext())
        rvVersions.adapter = versionsAdapter
        versionsAdapter.submitList(doc.versions)

        // Upload new version
        btnNewVersion.setOnClickListener {
            pendingUploadCallback = { _, fileName, fileSize, bytes ->
                val ext = fileName.substringAfterLast(".", "pdf")
                viewModel.uploadNewVersion(
                    documentId = doc.id,
                    fileName = fileName,
                    fileSizeBytes = fileSize,
                    fileType = ext,
                    changelog = "Updated to new version",
                    fileBytes = bytes
                )
                dialog.dismiss()
            }
            filePickerLauncher.launch("*/*")
        }

        // Team leader can delete
        btnDelete.visibility = if (isTeamLeader) View.VISIBLE else View.GONE
        btnDelete.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Delete Document")
                .setMessage("Are you sure you want to delete this document and all its versions?")
                .setPositiveButton("Delete") { _, _ ->
                    viewModel.deleteDocument(doc.id, teamId)
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun openFileUrl(storagePath: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val signedUrl = if (storagePath.startsWith("http://", ignoreCase = true) || storagePath.startsWith("https://", ignoreCase = true)) {
                storagePath
            } else {
                viewModel.getSignedUrl(storagePath)
            }
            if (!signedUrl.isNullOrBlank()) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(signedUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    startActivity(Intent.createChooser(intent, "Open file with"))
                } catch (_: Exception) {
                    Toast.makeText(requireContext(), "No application found to open file", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(requireContext(), "Unable to generate file download URL", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TEAM_ID = "arg_team_id"
        const val ARG_PROJECT_ID = "arg_project_id"
        const val ARG_IS_TEAM_LEADER = "arg_is_team_leader"

        fun newInstance(teamId: String, projectId: String? = null, isTeamLeader: Boolean = false): ProjectDocumentsFragment {
            return ProjectDocumentsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TEAM_ID, teamId)
                    putString(ARG_PROJECT_ID, projectId)
                    putBoolean(ARG_IS_TEAM_LEADER, isTeamLeader)
                }
            }
        }
    }
}
