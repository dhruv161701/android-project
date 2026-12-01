package com.marwadiuniversity.projam.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ReportDataPayload
import com.marwadiuniversity.projam.model.ReportType
import kotlinx.coroutines.launch
import java.io.File

class ReportsExportFragment : Fragment() {

    private val viewModel: ReportsExportViewModel by viewModels {
        ReportsExportViewModel.Factory(
            context = requireContext(),
            departmentId = arguments?.getString(ARG_DEPT_ID),
            academicPeriodId = arguments?.getString(ARG_PERIOD_ID)
        )
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var spinnerDept: Spinner
    private lateinit var spinnerPeriod: Spinner
    private lateinit var rgFormat: RadioGroup
    private lateinit var rvReportTypes: RecyclerView
    private lateinit var btnPreview: MaterialButton
    private lateinit var btnExport: MaterialButton
    private lateinit var pbLoading: ProgressBar

    private lateinit var adapter: ReportTypesAdapter
    private var isUpdatingSpinners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_reports_export, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        toolbar = view.findViewById(R.id.toolbar_reports_export)
        spinnerDept = view.findViewById(R.id.spinner_export_dept)
        spinnerPeriod = view.findViewById(R.id.spinner_export_period)
        rgFormat = view.findViewById(R.id.rg_export_format)
        rvReportTypes = view.findViewById(R.id.rv_report_types)
        btnPreview = view.findViewById(R.id.btn_preview_report)
        btnExport = view.findViewById(R.id.btn_export_report)
        pbLoading = view.findViewById(R.id.pb_export_loading)

        adapter = ReportTypesAdapter(ReportType.STUDENT_DIRECTORY) { selected ->
            viewModel.selectReportType(selected)
        }
        rvReportTypes.layoutManager = LinearLayoutManager(requireContext())
        rvReportTypes.adapter = adapter
    }

    private fun setupListeners() {
        toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        rgFormat.setOnCheckedChangeListener { _, checkedId ->
            val format = if (checkedId == R.id.rb_format_pdf) "PDF" else "CSV"
            viewModel.setExportFormat(format)
        }

        btnPreview.setOnClickListener {
            val state = viewModel.uiState.value as? ReportsExportUiState.Ready
            state?.previewPayload?.let { payload ->
                showPreviewDialog(payload)
            } ?: run {
                viewModel.loadPreview()
            }
        }

        btnExport.setOnClickListener {
            viewModel.exportReport(requireContext()) { file ->
                if (file != null) {
                    shareExportedFile(file)
                }
            }
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is ReportsExportUiState.Loading -> {
                            pbLoading.visibility = View.VISIBLE
                        }
                        is ReportsExportUiState.Ready -> {
                            pbLoading.visibility = if (state.isExporting || state.isLoadingPreview) View.VISIBLE else View.GONE
                            adapter.submitList(state.availableReportTypes)
                            adapter.setSelectedType(state.selectedReportType)
                            setupSpinners(state)

                            state.successMessage?.let {
                                Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                                viewModel.clearMessages()
                            }
                            state.errorMessage?.let {
                                Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
                                viewModel.clearMessages()
                            }
                        }
                        is ReportsExportUiState.Error -> {
                            pbLoading.visibility = View.GONE
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    private fun setupSpinners(state: ReportsExportUiState.Ready) {
        if (isUpdatingSpinners) return
        isUpdatingSpinners = true

        val deptOptions = mutableListOf("All Departments")
        deptOptions.addAll(state.departments.map { it.name })
        val deptAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, deptOptions)
        spinnerDept.adapter = deptAdapter

        val selectedDeptIndex = if (state.selectedDepartmentId != null) {
            val idx = state.departments.indexOfFirst { it.id == state.selectedDepartmentId }
            if (idx >= 0) idx + 1 else 0
        } else 0
        spinnerDept.setSelection(selectedDeptIndex, false)

        spinnerDept.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!isUpdatingSpinners) {
                    val chosenId = if (position == 0) null else state.departments.getOrNull(position - 1)?.id
                    viewModel.selectDepartment(chosenId)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val periodOptions = mutableListOf("All Academic Periods")
        periodOptions.addAll(state.academicPeriods.map { it.name })
        val periodAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, periodOptions)
        spinnerPeriod.adapter = periodAdapter

        val selectedPeriodIndex = if (state.selectedAcademicPeriodId != null) {
            val idx = state.academicPeriods.indexOfFirst { it.id == state.selectedAcademicPeriodId }
            if (idx >= 0) idx + 1 else 0
        } else 0
        spinnerPeriod.setSelection(selectedPeriodIndex, false)

        spinnerPeriod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!isUpdatingSpinners) {
                    val chosenId = if (position == 0) null else state.academicPeriods.getOrNull(position - 1)?.id
                    viewModel.selectAcademicPeriod(chosenId)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        isUpdatingSpinners = false
    }

    private fun showPreviewDialog(payload: ReportDataPayload) {
        val dialog = BottomSheetDialog(requireContext())
        val dialogView = layoutInflater.inflate(R.layout.dialog_export_preview, null)
        dialog.setContentView(dialogView)

        val tvTitle: TextView = dialogView.findViewById(R.id.tv_preview_title)
        val tvFilters: TextView = dialogView.findViewById(R.id.tv_preview_filters)
        val tvHeaders: TextView = dialogView.findViewById(R.id.tv_preview_headers)
        val tvSampleRows: TextView = dialogView.findViewById(R.id.tv_preview_sample_rows)
        val tvSummaryNotes: TextView = dialogView.findViewById(R.id.tv_preview_summary_notes)
        val btnDismiss: MaterialButton = dialogView.findViewById(R.id.btn_dismiss_preview)

        tvTitle.text = payload.title
        tvFilters.text = "${payload.departmentName} • ${payload.academicPeriodName} • ${payload.totalRecords} records"
        tvHeaders.text = payload.headers.joinToString(" | ")

        val sample = payload.rows.take(3).mapIndexed { i, row ->
            "${i + 1}. " + row.take(3).joinToString(" | ")
        }.joinToString("\n")
        tvSampleRows.text = if (sample.isNotBlank()) sample else "No records available."

        val summary = if (payload.summaryNotes.isNotEmpty()) payload.summaryNotes.joinToString("\n") else "Generated: ${payload.generatedAt}"
        tvSummaryNotes.text = summary

        btnDismiss.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun shareExportedFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider",
                file
            )

            val mimeType = if (file.name.endsWith(".pdf", ignoreCase = true)) "application/pdf" else "text/csv"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Projam Report: ${file.name}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(sendIntent, "Share Projam Report")
            startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Failed to share report: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val ARG_DEPT_ID = "arg_dept_id"
        private const val ARG_PERIOD_ID = "arg_period_id"

        fun newInstance(departmentId: String? = null, academicPeriodId: String? = null): ReportsExportFragment {
            return ReportsExportFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_DEPT_ID, departmentId)
                    putString(ARG_PERIOD_ID, academicPeriodId)
                }
            }
        }
    }
}
