package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.AcademicPeriod
import com.marwadiuniversity.projam.model.AuditLogItem
import com.marwadiuniversity.projam.model.DeliverableAnalyticsData
import com.marwadiuniversity.projam.model.Department
import com.marwadiuniversity.projam.model.FacultyWorkloadAnalytics
import com.marwadiuniversity.projam.model.HodAnalyticsSummary
import com.marwadiuniversity.projam.model.ProjectProgressAnalytics
import com.marwadiuniversity.projam.model.ReportDataPayload
import com.marwadiuniversity.projam.model.ReportExportRequest
import com.marwadiuniversity.projam.model.ReviewAnalyticsData
import kotlinx.coroutines.flow.Flow

interface AnalyticsRepository {
    suspend fun getDepartments(): Result<List<Department>>
    suspend fun getAcademicPeriods(departmentId: String? = null): Result<List<AcademicPeriod>>
    suspend fun getHodAnalyticsSummary(departmentId: String? = null, academicPeriodId: String? = null): Result<HodAnalyticsSummary>
    suspend fun getProjectProgressAnalytics(departmentId: String? = null, academicPeriodId: String? = null, status: String? = null): Result<List<ProjectProgressAnalytics>>
    suspend fun getFacultyWorkloadAnalytics(departmentId: String? = null, academicPeriodId: String? = null): Result<List<FacultyWorkloadAnalytics>>
    suspend fun getReviewAnalytics(departmentId: String? = null, academicPeriodId: String? = null, roundId: String? = null): Result<ReviewAnalyticsData>
    suspend fun getDeliverableAnalytics(departmentId: String? = null, academicPeriodId: String? = null): Result<DeliverableAnalyticsData>
    suspend fun getAuditLogs(query: String? = null, actionFilter: String? = null, entityFilter: String? = null, page: Int = 1, pageSize: Int = 30): Result<List<AuditLogItem>>
    suspend fun generateReportData(request: ReportExportRequest): Result<ReportDataPayload>
    fun observeAnalyticsRealtime(): Flow<String>
}
