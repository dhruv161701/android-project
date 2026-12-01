package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AnalyticsRepository
import com.marwadiuniversity.projam.data.AnalyticsRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.ReportExporter
import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.ReportExportRequest
import com.marwadiuniversity.projam.model.ReportType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReportsExportViewModel(
    private val repository: AnalyticsRepository,
    initialDepartmentId: String? = null,
    initialAcademicPeriodId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReportsExportUiState>(ReportsExportUiState.Loading)
    val uiState: StateFlow<ReportsExportUiState> = _uiState.asStateFlow()

    private var selectedReportType: ReportType = ReportType.STUDENT_DIRECTORY
    private var selectedDepartmentId: String? = initialDepartmentId
    private var selectedAcademicPeriodId: String? = initialAcademicPeriodId
    private var selectedFormat: String = "CSV"
    private var cachedDepartments: List<Department> = emptyList()
    private var cachedAcademicPeriods: List<AcademicPeriod> = emptyList()

    init {
        loadInitialData()
    }

    fun loadInitialData() {
        _uiState.value = ReportsExportUiState.Loading
        viewModelScope.launch {
            val deptsResult = repository.getDepartments()
            val periodsResult = repository.getAcademicPeriods(selectedDepartmentId)
            cachedDepartments = deptsResult.getOrNull() ?: emptyList()
            cachedAcademicPeriods = periodsResult.getOrNull() ?: emptyList()

            _uiState.value = ReportsExportUiState.Ready(
                availableReportTypes = ReportType.entries,
                selectedReportType = selectedReportType,
                departments = cachedDepartments,
                academicPeriods = cachedAcademicPeriods,
                selectedDepartmentId = selectedDepartmentId,
                selectedAcademicPeriodId = selectedAcademicPeriodId,
                selectedFormat = selectedFormat
            )
            loadPreview()
        }
    }

    fun selectReportType(type: ReportType) {
        if (selectedReportType == type) return
        selectedReportType = type
        updateReadyState()
        loadPreview()
    }

    fun selectDepartment(deptId: String?) {
        if (selectedDepartmentId == deptId) return
        selectedDepartmentId = if (deptId == "all" || deptId.isNullOrBlank()) null else deptId
        selectedAcademicPeriodId = null
        viewModelScope.launch {
            val periodsResult = repository.getAcademicPeriods(selectedDepartmentId)
            cachedAcademicPeriods = periodsResult.getOrNull() ?: emptyList()
            updateReadyState()
            loadPreview()
        }
    }

    fun selectAcademicPeriod(periodId: String?) {
        if (selectedAcademicPeriodId == periodId) return
        selectedAcademicPeriodId = if (periodId == "all" || periodId.isNullOrBlank()) null else periodId
        updateReadyState()
        loadPreview()
    }

    fun setExportFormat(format: String) {
        selectedFormat = if (format.equals("PDF", ignoreCase = true)) "PDF" else "CSV"
        updateReadyState()
    }

    fun loadPreview() {
        val currentState = _uiState.value as? ReportsExportUiState.Ready ?: return
        _uiState.value = currentState.copy(isLoadingPreview = true, errorMessage = null)

        viewModelScope.launch {
            val deptName = cachedDepartments.find { it.id == selectedDepartmentId }?.name
            val periodName = cachedAcademicPeriods.find { it.id == selectedAcademicPeriodId }?.name
            val request = ReportExportRequest(
                reportType = selectedReportType,
                departmentId = selectedDepartmentId,
                departmentName = deptName,
                academicPeriodId = selectedAcademicPeriodId,
                academicPeriodName = periodName,
                exportFormat = selectedFormat
            )

            val payloadResult = repository.generateReportData(request)
            val latestState = _uiState.value as? ReportsExportUiState.Ready ?: return@launch
            if (payloadResult.isSuccess) {
                _uiState.value = latestState.copy(
                    previewPayload = payloadResult.getOrNull(),
                    isLoadingPreview = false
                )
            } else {
                _uiState.value = latestState.copy(
                    isLoadingPreview = false,
                    errorMessage = payloadResult.exceptionOrNull()?.localizedMessage ?: "Failed to generate report preview."
                )
            }
        }
    }

    fun exportReport(context: Context, onComplete: (File?) -> Unit) {
        val currentState = _uiState.value as? ReportsExportUiState.Ready ?: return
        _uiState.value = currentState.copy(isExporting = true, successMessage = null, errorMessage = null)

        viewModelScope.launch {
            try {
                val deptName = cachedDepartments.find { it.id == selectedDepartmentId }?.name
                val periodName = cachedAcademicPeriods.find { it.id == selectedAcademicPeriodId }?.name
                val request = ReportExportRequest(
                    reportType = selectedReportType,
                    departmentId = selectedDepartmentId,
                    departmentName = deptName,
                    academicPeriodId = selectedAcademicPeriodId,
                    academicPeriodName = periodName,
                    exportFormat = selectedFormat
                )

                val payloadResult = repository.generateReportData(request)
                if (payloadResult.isFailure) {
                    val latest = _uiState.value as? ReportsExportUiState.Ready ?: return@launch
                    _uiState.value = latest.copy(
                        isExporting = false,
                        errorMessage = payloadResult.exceptionOrNull()?.localizedMessage ?: "Export data generation failed."
                    )
                    onComplete(null)
                    return@launch
                }

                val payload = payloadResult.getOrNull()!!
                val file = withContext(Dispatchers.IO) {
                    val reportsDir = File(context.filesDir, "reports").apply { if (!exists()) mkdirs() }
                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                    val ext = if (selectedFormat == "PDF") "pdf" else "csv"
                    val outFile = File(reportsDir, "${selectedReportType.defaultFilename}_$timestamp.$ext")

                    if (selectedFormat == "PDF") {
                        ReportExporter.exportToPdf(payload, outFile)
                    } else {
                        ReportExporter.exportToCsv(payload, outFile)
                    }
                }

                val latest = _uiState.value as? ReportsExportUiState.Ready ?: return@launch
                _uiState.value = latest.copy(
                    isExporting = false,
                    exportedFile = file,
                    successMessage = "Report exported successfully: ${file.name}"
                )
                onComplete(file)
            } catch (e: Exception) {
                val latest = _uiState.value as? ReportsExportUiState.Ready ?: return@launch
                _uiState.value = latest.copy(
                    isExporting = false,
                    errorMessage = e.localizedMessage ?: "Failed to write exported file."
                )
                onComplete(null)
            }
        }
    }

    fun clearMessages() {
        val currentState = _uiState.value as? ReportsExportUiState.Ready ?: return
        _uiState.value = currentState.copy(successMessage = null, errorMessage = null)
    }

    private fun updateReadyState() {
        val currentState = _uiState.value as? ReportsExportUiState.Ready ?: return
        _uiState.value = currentState.copy(
            selectedReportType = selectedReportType,
            selectedDepartmentId = selectedDepartmentId,
            selectedAcademicPeriodId = selectedAcademicPeriodId,
            selectedFormat = selectedFormat,
            departments = cachedDepartments,
            academicPeriods = cachedAcademicPeriods
        )
    }

    class Factory(
        private val context: Context,
        private val departmentId: String? = null,
        private val academicPeriodId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val devPrefs = DevRolePreferences.getInstance(context)
            val repo = AnalyticsRepositoryImpl(devRolePreferences = devPrefs)
            return ReportsExportViewModel(repo, departmentId, academicPeriodId) as T
        }
    }
}
