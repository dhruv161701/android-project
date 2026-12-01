package com.marwadiuniversity.projam.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentHodDeliverablesBinding
import com.marwadiuniversity.projam.model.DocumentCategory
import com.marwadiuniversity.projam.model.ProjectDeliverable
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class HodDeliverablesFragment : Fragment() {

    private var _binding: FragmentHodDeliverablesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HodDeliverablesViewModel by viewModels {
        HodDeliverablesViewModel.Factory(requireContext())
    }

    private lateinit var deliverablesAdapter: HodDeliverablesAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHodDeliverablesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupFilters()
        setupRecyclerView()
        observeUiState()

        binding.fabCreateDeliverable.setOnClickListener {
            showCreateEditDeliverableDialog(null)
        }
    }

    private fun setupToolbar() {
        binding.toolbarHodDeliverables.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnRefreshHodDeliverables.setOnClickListener {
            viewModel.loadDeliverables(silent = false)
        }
    }

    private fun setupFilters() {
        binding.chipGroupHodFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when (checkedIds.firstOrNull()) {
                R.id.chip_hod_published -> "published"
                R.id.chip_hod_draft -> "draft"
                R.id.chip_hod_archived -> "archived"
                else -> null
            }
            viewModel.setStatusFilter(filter)
        }
    }

    private fun setupRecyclerView() {
        deliverablesAdapter = HodDeliverablesAdapter(
            onEditClick = { deliverable -> showCreateEditDeliverableDialog(deliverable) },
            onArchiveClick = { deliverable ->
                if (deliverable.status.equals("draft", ignoreCase = true)) {
                    viewModel.publishDeliverable(deliverable.id)
                } else {
                    viewModel.archiveDeliverable(deliverable.id)
                }
            }
        )
        binding.rvHodDeliverables.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = deliverablesAdapter
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressHodDeliverables.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    deliverablesAdapter.submitList(state.deliverables)

                    binding.layoutEmptyHodDeliverables.visibility =
                        if (!state.isLoading && state.deliverables.isEmpty()) View.VISIBLE else View.GONE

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

    private fun showCreateEditDeliverableDialog(existing: ProjectDeliverable?) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_deliverable, null)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        val tvTitleHeader = dialogView.findViewById<TextView>(R.id.tv_dialog_deliverable_title)
        val etTitle = dialogView.findViewById<TextInputEditText>(R.id.et_deliv_title)
        val actvCategory = dialogView.findViewById<AutoCompleteTextView>(R.id.actv_deliv_category)
        val etDueDate = dialogView.findViewById<TextInputEditText>(R.id.et_deliv_due_date)
        val etDesc = dialogView.findViewById<TextInputEditText>(R.id.et_deliv_description)
        val etInstructions = dialogView.findViewById<TextInputEditText>(R.id.et_deliv_instructions)
        val etMaxSize = dialogView.findViewById<TextInputEditText>(R.id.et_deliv_max_size)
        val cbPdf = dialogView.findViewById<MaterialCheckBox>(R.id.cb_format_pdf)
        val cbDocx = dialogView.findViewById<MaterialCheckBox>(R.id.cb_format_docx)
        val cbPptx = dialogView.findViewById<MaterialCheckBox>(R.id.cb_format_pptx)
        val cbZip = dialogView.findViewById<MaterialCheckBox>(R.id.cb_format_zip)
        val switchRequired = dialogView.findViewById<MaterialSwitch>(R.id.switch_deliv_required)
        val switchAllowLate = dialogView.findViewById<MaterialSwitch>(R.id.switch_deliv_allow_late)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_cancel_create_deliv)
        val btnSaveDraft = dialogView.findViewById<MaterialButton>(R.id.btn_save_draft_deliv)
        val btnPublish = dialogView.findViewById<MaterialButton>(R.id.btn_publish_deliv)
        val progress = dialogView.findViewById<View>(R.id.progress_create_deliv)

        tvTitleHeader.text = if (existing == null) "Configure Deliverable" else "Edit Deliverable"

        // Setup Category dropdown
        val categories = DocumentCategory.entries
        val catAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, categories.map { it.displayName })
        actvCategory.setAdapter(catAdapter)

        // Setup Due Date Picker
        val calendar = Calendar.getInstance()
        etDueDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    TimePickerDialog(
                        requireContext(),
                        { _, hourOfDay, minute ->
                            val formatted = String.format(Locale.US, "%04d-%02d-%02d %02d:%02d:00", year, month + 1, dayOfMonth, hourOfDay, minute)
                            etDueDate.setText(formatted)
                        },
                        calendar.get(Calendar.HOUR_OF_DAY),
                        calendar.get(Calendar.MINUTE),
                        true
                    ).show()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        // Pre-fill existing data if editing
        if (existing != null) {
            etTitle.setText(existing.title)
            val existingCat = categories.find { it.technicalName == existing.requiredCategory } ?: DocumentCategory.PROJECT_REPORT
            actvCategory.setText(existingCat.displayName, false)
            etDueDate.setText(existing.dueDate)
            etDesc.setText(existing.description ?: "")
            etInstructions.setText(existing.submissionInstructions ?: "")
            etMaxSize.setText(existing.maxFileSizeMb.toString())
            cbPdf.isChecked = existing.allowedFormats.any { it.equals("pdf", ignoreCase = true) }
            cbDocx.isChecked = existing.allowedFormats.any { it.equals("docx", ignoreCase = true) || it.equals("doc", ignoreCase = true) }
            cbPptx.isChecked = existing.allowedFormats.any { it.equals("pptx", ignoreCase = true) || it.equals("ppt", ignoreCase = true) }
            cbZip.isChecked = existing.allowedFormats.any { it.equals("zip", ignoreCase = true) }
            switchRequired.isChecked = existing.isRequired
            switchAllowLate.isChecked = existing.allowLateSubmissions
        } else {
            actvCategory.setText(DocumentCategory.PROJECT_REPORT.displayName, false)
            cbPdf.isChecked = true
            cbDocx.isChecked = true
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        fun submitForm(targetStatus: String) {
            val title = etTitle.text?.toString()?.trim() ?: ""
            if (title.isBlank()) {
                Toast.makeText(requireContext(), "Please enter a deliverable title", Toast.LENGTH_SHORT).show()
                return
            }

            val dueDate = etDueDate.text?.toString()?.trim() ?: ""
            if (dueDate.isBlank()) {
                Toast.makeText(requireContext(), "Please select a deadline", Toast.LENGTH_SHORT).show()
                return
            }

            val chosenCatName = actvCategory.text.toString()
            val category = categories.find { it.displayName == chosenCatName } ?: DocumentCategory.PROJECT_REPORT

            val formats = mutableListOf<String>()
            if (cbPdf.isChecked) formats.add("pdf")
            if (cbDocx.isChecked) formats.add("docx")
            if (cbPptx.isChecked) formats.add("pptx")
            if (cbZip.isChecked) formats.add("zip")
            if (formats.isEmpty()) formats.add("pdf")

            val maxSize = etMaxSize.text?.toString()?.toIntOrNull() ?: 25

            progress.visibility = View.VISIBLE
            btnSaveDraft.isEnabled = false
            btnPublish.isEnabled = false

            viewModel.saveDeliverable(
                id = existing?.id,
                title = title,
                description = etDesc.text?.toString()?.trim()?.takeIf { it.isNotEmpty() },
                instructions = etInstructions.text?.toString()?.trim()?.takeIf { it.isNotEmpty() },
                dueDate = dueDate,
                requiredCategory = category.technicalName,
                allowedFormats = formats,
                maxFileSizeMb = maxSize,
                isRequired = switchRequired.isChecked,
                allowLate = switchAllowLate.isChecked,
                status = targetStatus,
                departmentId = existing?.departmentId,
                periodId = existing?.academicPeriodId
            )
            dialog.dismiss()
        }

        btnSaveDraft.setOnClickListener { submitForm("draft") }
        btnPublish.setOnClickListener { submitForm("published") }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): HodDeliverablesFragment = HodDeliverablesFragment()
    }
}
