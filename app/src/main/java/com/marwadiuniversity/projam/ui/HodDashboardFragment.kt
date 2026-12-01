package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import kotlinx.coroutines.launch

import androidx.fragment.app.activityViewModels
import com.marwadiuniversity.projam.model.UserRole

class HodDashboardFragment : Fragment() {

    private val viewModel: HodDashboardViewModel by viewModels {
        HodDashboardViewModel.Factory(requireContext())
    }

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private lateinit var tvHodName: TextView
    private lateinit var tvHodDeptRole: TextView
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnSignOut: ImageButton
    private lateinit var progressLoading: ProgressBar
    private lateinit var tvErrorBanner: TextView

    private lateinit var btnActionFaculty: MaterialButton
    private lateinit var btnActionUsers: MaterialButton
    private lateinit var btnActionReviews: MaterialButton
    private lateinit var btnActionResults: MaterialButton
    private lateinit var btnActionAnnouncements: MaterialButton
    private lateinit var btnActionDeliverables: MaterialButton
    private lateinit var btnActionAuditLogs: MaterialButton
    private lateinit var btnActionReports: MaterialButton
    private lateinit var btnHodNotifications: View

    private lateinit var tvOverviewDeptName: TextView
    private lateinit var tvActivePeriodPill: TextView
    private lateinit var tvDeptStudentsCount: TextView
    private lateinit var tvDeptFacultyCount: TextView
    private lateinit var tvDeptProjectsCount: TextView

    private lateinit var tvStatTotalStudents: TextView
    private lateinit var tvStatTotalFaculty: TextView
    private lateinit var tvStatActiveTeams: TextView
    private lateinit var tvStatActiveProjects: TextView
    private lateinit var tvStatAssignedGuides: TextView
    private lateinit var tvStatTeamsWithoutGuide: TextView

    private lateinit var tvViewAllFaculty: TextView
    private lateinit var rvGuideDistribution: RecyclerView
    private lateinit var rvRecentActivity: RecyclerView
    private lateinit var tvEmptyActivity: TextView

    private val guideDistributionAdapter = HodGuideDistributionAdapter(
        onItemClick = {
            openFacultyDirectory()
        }
    )
    private val recentActivityAdapter = HodRecentActivityAdapter()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_hod_dashboard, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        tvHodName = view.findViewById(R.id.tv_hod_name)
        tvHodDeptRole = view.findViewById(R.id.tv_hod_dept_role)
        btnRefresh = view.findViewById(R.id.btn_refresh)
        btnSignOut = view.findViewById(R.id.btn_sign_out)
        progressLoading = view.findViewById(R.id.progress_loading)
        tvErrorBanner = view.findViewById(R.id.tv_error_banner)

        btnActionFaculty = view.findViewById(R.id.btn_action_faculty)
        btnActionUsers = view.findViewById(R.id.btn_action_users)
        btnActionReviews = view.findViewById(R.id.btn_action_reviews)
        btnActionResults = view.findViewById(R.id.btn_action_results)
        btnActionAnnouncements = view.findViewById(R.id.btn_action_announcements)
        btnActionDeliverables = view.findViewById(R.id.btn_action_deliverables)
        btnActionAuditLogs = view.findViewById(R.id.btn_action_audit_logs)
        btnActionReports = view.findViewById(R.id.btn_action_reports)
        btnHodNotifications = view.findViewById(R.id.btn_hod_notifications)

        tvOverviewDeptName = view.findViewById(R.id.tv_overview_dept_name)
        tvActivePeriodPill = view.findViewById(R.id.tv_active_period_pill)
        tvDeptStudentsCount = view.findViewById(R.id.tv_dept_students_count)
        tvDeptFacultyCount = view.findViewById(R.id.tv_dept_faculty_count)
        tvDeptProjectsCount = view.findViewById(R.id.tv_dept_projects_count)

        tvStatTotalStudents = view.findViewById(R.id.tv_stat_total_students)
        tvStatTotalFaculty = view.findViewById(R.id.tv_stat_total_faculty)
        tvStatActiveTeams = view.findViewById(R.id.tv_stat_active_teams)
        tvStatActiveProjects = view.findViewById(R.id.tv_stat_active_projects)
        tvStatAssignedGuides = view.findViewById(R.id.tv_stat_assigned_guides)
        tvStatTeamsWithoutGuide = view.findViewById(R.id.tv_stat_teams_without_guide)

        tvViewAllFaculty = view.findViewById(R.id.tv_view_all_faculty)
        rvGuideDistribution = view.findViewById(R.id.rv_guide_distribution)
        rvRecentActivity = view.findViewById(R.id.rv_recent_activity)
        tvEmptyActivity = view.findViewById(R.id.tv_empty_activity)

        rvGuideDistribution.layoutManager = LinearLayoutManager(requireContext())
        rvGuideDistribution.adapter = guideDistributionAdapter

        rvRecentActivity.layoutManager = LinearLayoutManager(requireContext())
        rvRecentActivity.adapter = recentActivityAdapter
    }

    private fun setupListeners() {
        btnRefresh.setOnClickListener {
            viewModel.loadDashboard()
        }

        btnRefresh.setOnLongClickListener {
            showRoleSwitchDialog()
            true
        }

        btnSignOut.setOnClickListener {
            authViewModel.signOut()
        }

        btnActionFaculty.setOnClickListener {
            openFacultyDirectory()
        }

        tvViewAllFaculty.setOnClickListener {
            openFacultyDirectory()
        }

        btnActionUsers.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, UserDirectoryFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        btnActionReviews.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, ReviewManagementFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        btnActionResults.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, HodResultDashboardFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        btnActionAnnouncements.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, HodAnnouncementManagementFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        btnActionDeliverables.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, HodDeliverablesFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }


        btnActionAuditLogs.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, AuditLogsFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        btnActionReports.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, ReportsExportFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }

        btnHodNotifications.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, NotificationCenterFragment.newInstance())
                .addToBackStack(null)
                .commit()
        }
    }

    private fun openFacultyDirectory() {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, FacultyDirectoryFragment.newInstance())
            .addToBackStack(null)
            .commit()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    state.hodProfile?.let { user ->
                        tvHodName.text = user.name
                    }

                    val overview = state.overview
                    tvHodDeptRole.text = "Head of Department • ${overview.departmentName}"
                    tvOverviewDeptName.text = overview.departmentName
                    tvActivePeriodPill.visibility = View.GONE

                    tvDeptStudentsCount.text = overview.registeredStudentsInDept.toString()
                    tvDeptFacultyCount.text = overview.facultyInDept.toString()
                    tvDeptProjectsCount.text = overview.activeProjectsInDept.toString()

                    tvStatTotalStudents.text = overview.totalStudents.toString()
                    tvStatTotalFaculty.text = overview.totalFaculty.toString()
                    tvStatActiveTeams.text = overview.totalActiveTeams.toString()
                    tvStatActiveProjects.text = overview.totalActiveProjects.toString()
                    tvStatAssignedGuides.text = overview.totalAssignedGuides.toString()
                    tvStatTeamsWithoutGuide.text = overview.teamsWithoutGuide.toString()

                    guideDistributionAdapter.updateList(overview.guideDistribution.take(5))

                    if (overview.recentActivity.isEmpty()) {
                        tvEmptyActivity.visibility = View.VISIBLE
                        rvRecentActivity.visibility = View.GONE
                    } else {
                        tvEmptyActivity.visibility = View.GONE
                        rvRecentActivity.visibility = View.VISIBLE
                        recentActivityAdapter.updateList(overview.recentActivity)
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        tvErrorBanner.visibility = View.VISIBLE
                        tvErrorBanner.text = state.errorMessage
                    } else {
                        tvErrorBanner.visibility = View.GONE
                    }
                }
            }
        }
    }

    private fun showRoleSwitchDialog() {
        val roles = arrayOf("Student Panel", "Faculty Panel", "HOD Panel")
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("Switch Panel (Dev Testing)")
            .setItems(roles) { _, which ->
                val targetRole = when (which) {
                    0 -> UserRole.STUDENT
                    1 -> UserRole.FACULTY
                    else -> UserRole.HOD
                }
                authViewModel.switchRoleDev(targetRole)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    companion object {
        fun newInstance(): HodDashboardFragment = HodDashboardFragment()
    }
}
