package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.textfield.TextInputEditText
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentHodAnnouncementManagementBinding
import com.marwadiuniversity.projam.model.AnnouncementItem
import kotlinx.coroutines.launch
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts

class HodAnnouncementManagementFragment : Fragment() {

    private var _binding: FragmentHodAnnouncementManagementBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HodAnnouncementManagementViewModel by viewModels {
        HodAnnouncementManagementViewModel.Factory(requireContext())
    }

    private lateinit var adapter: HodAnnouncementsAdapter

    private var pendingUploadCallback: ((android.net.Uri) -> Unit)? = null
    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pendingUploadCallback?.invoke(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHodAnnouncementManagementBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupToolbar()
        setupFilters()
        setupSearch()
        setupRecyclerView()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnCreateAnnouncement.setOnClickListener {
            showCreateOrEditDialog(null)
        }
    }

    private fun setupFilters() {
        binding.chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            when (checkedIds.firstOrNull()) {
                R.id.chip_status_all -> viewModel.setStatusFilter("all")
                R.id.chip_status_published -> viewModel.setStatusFilter("published")
                R.id.chip_status_draft -> viewModel.setStatusFilter("draft")
                R.id.chip_status_archived -> viewModel.setStatusFilter("archived")
            }
        }
    }

    private fun setupSearch() {
        binding.etSearchAnnouncements.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                viewModel.setSearchQuery(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupRecyclerView() {
        adapter = HodAnnouncementsAdapter(
            onPublishClick = { item -> confirmPublish(item) },
            onEditClick = { item -> showCreateOrEditDialog(item) },
            onArchiveClick = { item -> confirmArchive(item) },
            onItemClick = { item -> showCreateOrEditDialog(item) }
        )
        binding.rvHodAnnouncements.layoutManager = LinearLayoutManager(requireContext())
        binding.rvHodAnnouncements.adapter = adapter
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderUi(state)
                }
            }
        }
    }

    private fun renderUi(state: HodAnnouncementManagementUiState) {
        binding.progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

        // Banner
        if (!state.actionSuccessMessage.isNullOrBlank()) {
            binding.tvNotificationBanner.visibility = View.VISIBLE
            binding.tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_success)
            binding.tvNotificationBanner.setTextColor(0xFF3F5F45.toInt())
            binding.tvNotificationBanner.text = state.actionSuccessMessage
        } else if (!state.errorMessage.isNullOrBlank()) {
            binding.tvNotificationBanner.visibility = View.VISIBLE
            binding.tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_error)
            binding.tvNotificationBanner.setTextColor(0xFFB85C38.toInt())
            binding.tvNotificationBanner.text = state.errorMessage
        } else {
            binding.tvNotificationBanner.visibility = View.GONE
        }

        adapter.submitList(state.announcements)

        if (state.announcements.isEmpty() && !state.isLoading) {
            binding.layoutEmptyState.visibility = View.VISIBLE
        } else {
            binding.layoutEmptyState.visibility = View.GONE
        }
    }

    private fun confirmPublish(item: AnnouncementItem) {
        AlertDialog.Builder(requireContext())
            .setTitle("Publish Announcement")
            .setMessage("Are you sure you want to broadcast '${item.title}' to ${item.formattedAudience}? Notifications will be dispatched to all eligible recipients.")
            .setPositiveButton("Publish") { _, _ ->
                viewModel.publishAnnouncement(item.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmArchive(item: AnnouncementItem) {
        AlertDialog.Builder(requireContext())
            .setTitle("Archive Announcement")
            .setMessage("Are you sure you want to archive '${item.title}'? It will no longer appear on recipient feeds.")
            .setPositiveButton("Archive") { _, _ ->
                viewModel.archiveAnnouncement(item.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCreateOrEditDialog(existing: AnnouncementItem?) {
        val dialog = BottomSheetDialog(requireContext())
        val dialogView = layoutInflater.inflate(R.layout.dialog_create_edit_announcement, null)
        dialog.setContentView(dialogView)

        val tvDialogTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_title)
        val etTitle = dialogView.findViewById<TextInputEditText>(R.id.et_announcement_title)
        val actvCategory = dialogView.findViewById<AutoCompleteTextView>(R.id.actv_category)
        val actvAudience = dialogView.findViewById<AutoCompleteTextView>(R.id.actv_target_audience)
        val etMessage = dialogView.findViewById<TextInputEditText>(R.id.et_announcement_message)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_dialog_cancel)
        val btnSaveDraft = dialogView.findViewById<Button>(R.id.btn_save_draft)
        val btnPublishNow = dialogView.findViewById<Button>(R.id.btn_publish_now)

        val categories = listOf("General", "Academic", "Review", "Submission", "Urgent")
        actvCategory.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, categories))

        val audiences = listOf("All Users", "Students Only", "Faculty / Guides Only", "Review Panel Only", "My Department", "Academic Period")
        actvAudience.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, audiences))

        if (existing != null) {
            tvDialogTitle.text = "Edit Announcement"
            etTitle.setText(existing.title)
            etMessage.setText(existing.message)
            actvCategory.setText(existing.formattedCategory, false)
            actvAudience.setText(existing.formattedAudience, false)
        } else {
            tvDialogTitle.text = "Create Announcement"
        }

        var attachedUrl = existing?.attachmentUrl
        var attachedName = existing?.attachmentName

        val btnAttach = dialogView.findViewById<Button>(R.id.btn_attach_document)
        val tvAttachedFileName = dialogView.findViewById<TextView>(R.id.tv_attached_file_name)
        val btnRemoveAttachment = dialogView.findViewById<ImageView>(R.id.btn_remove_attachment)
        val progressUpload = dialogView.findViewById<ProgressBar>(R.id.progress_attachment_upload)

        fun updateAttachmentUi() {
            if (!attachedUrl.isNullOrBlank()) {
                tvAttachedFileName.text = attachedName ?: "File attached (Cloudinary)"
                btnRemoveAttachment.visibility = View.VISIBLE
            } else {
                tvAttachedFileName.text = "No file attached (Max 10MB)"
                btnRemoveAttachment.visibility = View.GONE
            }
        }
        updateAttachmentUi()

        btnRemoveAttachment.setOnClickListener {
            attachedUrl = null
            attachedName = null
            updateAttachmentUi()
        }

        btnAttach.setOnClickListener {
            pendingUploadCallback = { uri ->
                var fileName = "document_${System.currentTimeMillis()}.pdf"
                var fileSize = 0L
                try {
                    val cursor = requireContext().contentResolver.query(uri, null, null, null, null)
                    cursor?.use { c ->
                        if (c.moveToFirst()) {
                            val nameIdx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                            if (nameIdx != -1) fileName = c.getString(nameIdx)
                            if (sizeIdx != -1) fileSize = c.getLong(sizeIdx)
                        }
                    }
                } catch (_: Exception) {}

                if (fileSize > 10 * 1024 * 1024L) {
                    Toast.makeText(requireContext(), "File size exceeds 10MB limit. Please choose a file under 10MB.", Toast.LENGTH_LONG).show()
                } else {
                    val bytes = try {
                        requireContext().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    } catch (e: Exception) {
                        Toast.makeText(requireContext(), "Failed to read file: ${e.message}", Toast.LENGTH_SHORT).show()
                        null
                    }

                    if (bytes == null || bytes.isEmpty()) {
                        Toast.makeText(requireContext(), "Selected file is empty or unreadable.", Toast.LENGTH_SHORT).show()
                    } else if (bytes.size > 10 * 1024 * 1024) {
                        Toast.makeText(requireContext(), "File size exceeds 10MB limit. Please choose a file under 10MB.", Toast.LENGTH_LONG).show()
                    } else {
                    progressUpload.visibility = View.VISIBLE
                    btnAttach.isEnabled = false
                    val ext = fileName.substringAfterLast(".", "pdf")
                    val mimeType = when (ext.lowercase()) {
                        "pdf" -> "application/pdf"
                        "png" -> "image/png"
                        "jpg", "jpeg" -> "image/jpeg"
                        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        "doc" -> "application/msword"
                        else -> "application/octet-stream"
                    }

                    lifecycleScope.launch {
                        val result = com.marwadiuniversity.projam.data.CloudinaryStorageService.getInstance()
                            .uploadFile(bytes, fileName, mimeType, "projam_announcements")
                        progressUpload.visibility = View.GONE
                        btnAttach.isEnabled = true
                        result.onSuccess { secureUrl ->
                            attachedUrl = secureUrl
                            attachedName = fileName
                            updateAttachmentUi()
                            Toast.makeText(requireContext(), "Document uploaded to Cloudinary successfully!", Toast.LENGTH_SHORT).show()
                        }.onFailure { ex ->
                            Toast.makeText(requireContext(), "Cloudinary Upload Failed: ${ex.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            }
            filePickerLauncher.launch("*/*")
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSaveDraft.setOnClickListener {
            val title = etTitle.text?.toString()?.trim() ?: ""
            val message = etMessage.text?.toString()?.trim() ?: ""
            val cat = mapCategory(actvCategory.text.toString())
            val aud = mapAudience(actvAudience.text.toString())

            viewModel.saveAnnouncement(
                id = existing?.id,
                title = title,
                message = message,
                category = cat,
                targetAudience = aud,
                attachmentUrl = attachedUrl,
                attachmentName = attachedName
            )
            dialog.dismiss()
        }

        btnPublishNow.setOnClickListener {
            val title = etTitle.text?.toString()?.trim() ?: ""
            val message = etMessage.text?.toString()?.trim() ?: ""
            val cat = mapCategory(actvCategory.text.toString())
            val aud = mapAudience(actvAudience.text.toString())

            viewModel.saveAnnouncement(
                id = existing?.id,
                title = title,
                message = message,
                category = cat,
                targetAudience = aud,
                attachmentUrl = attachedUrl,
                attachmentName = attachedName,
                publishImmediately = true
            )
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun mapCategory(display: String): String {
        return when (display.lowercase()) {
            "academic" -> "academic"
            "review" -> "review"
            "submission" -> "submission"
            "urgent" -> "urgent"
            else -> "general"
        }
    }

    private fun mapAudience(display: String): String {
        return when {
            display.contains("student", ignoreCase = true) -> "students"
            display.contains("guide", ignoreCase = true) -> "guides"
            display.contains("review", ignoreCase = true) -> "reviewers"
            display.contains("department", ignoreCase = true) -> "department"
            display.contains("period", ignoreCase = true) -> "period"
            else -> "all"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): HodAnnouncementManagementFragment = HodAnnouncementManagementFragment()
    }
}
