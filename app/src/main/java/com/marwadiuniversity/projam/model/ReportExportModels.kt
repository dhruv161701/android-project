package com.marwadiuniversity.projam.model

data class ReportExportRequest(
    val reportType: ReportType,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicPeriodId: String? = null,
    val academicPeriodName: String? = null,
    val semester: String? = null,
    val statusFilter: String? = null,
    val exportFormat: String = "CSV" // "CSV" or "PDF"
)

data class ReportDataPayload(
    val title: String,
    val generatedAt: String,
    val departmentName: String,
    val academicPeriodName: String,
    val filtersDescription: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryNotes: List<String> = emptyList()
) {
    val totalRecords: Int get() = rows.size
}
