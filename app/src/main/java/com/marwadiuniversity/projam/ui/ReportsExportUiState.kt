package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.ReportDataPayload
import com.marwadiuniversity.projam.model.ReportType
import java.io.File

sealed class ReportsExportUiState {
    object Loading : ReportsExportUiState()

    data class Ready(
        val availableReportTypes: List<ReportType> = ReportType.entries,
        val selectedReportType: ReportType = ReportType.STUDENT_DIRECTORY,
        val departments: List<Department> = emptyList(),
        val academicPeriods: List<AcademicPeriod> = emptyList(),
        val selectedDepartmentId: String? = null,
        val selectedAcademicPeriodId: String? = null,
        val selectedFormat: String = "CSV", // "CSV" or "PDF"
        val previewPayload: ReportDataPayload? = null,
        val isLoadingPreview: Boolean = false,
        val isExporting: Boolean = false,
        val exportedFile: File? = null,
        val successMessage: String? = null,
        val errorMessage: String? = null
    ) : ReportsExportUiState()

    data class Error(val message: String) : ReportsExportUiState()
}
