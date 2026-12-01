package com.marwadiuniversity.projam.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import java.text.SimpleDateFormat
import java.util.Date
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.PanelFacultyMember
import com.marwadiuniversity.projam.model.ReviewPanel
import com.marwadiuniversity.projam.model.ReviewRoundStatus
import com.marwadiuniversity.projam.model.ReviewRoundValidation
import com.marwadiuniversity.projam.model.ReviewTeamSchedule
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class ReviewDetailsFragment : Fragment() {

    private lateinit var reviewRoundId: String

    private val viewModel: ReviewDetailsViewModel by viewModels {
        ReviewDetailsViewModel.Factory(requireContext(), reviewRoundId)
    }

    private lateinit var btnBack: ImageButton
    private lateinit var tvHeaderRoundName: TextView
    private lateinit var tvHeaderRoundSubtitle: TextView
    private lateinit var btnPublishReview: MaterialButton
    private lateinit var progressLoading: ProgressBar
    private lateinit var tvErrorBanner: TextView
    private lateinit var tvSuccessBanner: TextView

    private lateinit var tvInfoDates: TextView
    private lateinit var tvInfoPeriod: TextView
    private lateinit var tvInfoStatus: TextView

    private lateinit var tabBtnCriteria: MaterialButton
    private lateinit var tabBtnTeams: MaterialButton
    private lateinit var tabBtnPanels: MaterialButton

    private lateinit var layoutTabCriteria: LinearLayout
    private lateinit var layoutTabTeams: LinearLayout
    private lateinit var layoutTabPanels: LinearLayout

    // Criteria tab views
    private lateinit var tvTotalMaxMarks: TextView
    private lateinit var btnAddCriterion: MaterialButton
    private lateinit var tvEmptyCriteria: TextView
    private lateinit var rvCriteria: RecyclerView

    // Teams tab views
    private lateinit var btnScheduleTeam: MaterialButton
    private lateinit var tvEmptySchedules: TextView
    private lateinit var rvTeamSchedules: RecyclerView

    // Panels tab views
    private lateinit var btnCreatePanel: MaterialButton
    private lateinit var tvEmptyPanels: TextView
    private lateinit var rvPanels: RecyclerView

    private val criteriaAdapter = EvaluationCriteriaAdapter(
        onEdit = { criterion -> showCriterionDialog(criterion) },
        onDelete = { criterion -> confirmDeleteCriterion(criterion) }
    )

    private val schedulesAdapter = ReviewTeamSchedulesAdapter(
        onEditSlot = { schedule -> showScheduleDialog(schedule) },
        onRemoveTeam = { schedule -> confirmRemoveTeam(schedule) }
    )

    private val panelsAdapter = ReviewPanelsAdapter(
        onAddReviewer = { panel -> showAssignFacultyDialog(panel) },
        onEditPanel = { panel -> showPanelDialog(panel) },
        onDeletePanel = { panel -> confirmDeletePanel(panel) },
        onRemoveFaculty = { panel, member -> confirmRemoveFaculty(panel, member) }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reviewRoundId = arguments?.getString(ARG_REVIEW_ROUND_ID).orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_review_details, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        btnBack = view.findViewById(R.id.btn_back)
        tvHeaderRoundName = view.findViewById(R.id.tv_header_round_name)
        tvHeaderRoundSubtitle = view.findViewById(R.id.tv_header_round_subtitle)
        btnPublishReview = view.findViewById(R.id.btn_publish_review)
        progressLoading = view.findViewById(R.id.progress_loading)
        tvErrorBanner = view.findViewById(R.id.tv_error_banner)
        tvSuccessBanner = view.findViewById(R.id.tv_success_banner)

        tvInfoDates = view.findViewById(R.id.tv_info_dates)
        tvInfoPeriod = view.findViewById(R.id.tv_info_period)
        tvInfoStatus = view.findViewById(R.id.tv_info_status)

        tabBtnCriteria = view.findViewById(R.id.tab_btn_criteria)
        tabBtnTeams = view.findViewById(R.id.tab_btn_teams)
        tabBtnPanels = view.findViewById(R.id.tab_btn_panels)

        layoutTabCriteria = view.findViewById(R.id.layout_tab_criteria)
        layoutTabTeams = view.findViewById(R.id.layout_tab_teams)
        layoutTabPanels = view.findViewById(R.id.layout_tab_panels)

        tvTotalMaxMarks = view.findViewById(R.id.tv_total_max_marks)
        btnAddCriterion = view.findViewById(R.id.btn_add_criterion)
        tvEmptyCriteria = view.findViewById(R.id.tv_empty_criteria)
        rvCriteria = view.findViewById(R.id.rv_criteria)

        btnScheduleTeam = view.findViewById(R.id.btn_schedule_team)
        tvEmptySchedules = view.findViewById(R.id.tv_empty_schedules)
        rvTeamSchedules = view.findViewById(R.id.rv_team_schedules)

        btnCreatePanel = view.findViewById(R.id.btn_create_panel)
        tvEmptyPanels = view.findViewById(R.id.tv_empty_panels)
        rvPanels = view.findViewById(R.id.rv_panels)

        rvCriteria.layoutManager = LinearLayoutManager(requireContext())
        rvCriteria.adapter = criteriaAdapter

        rvTeamSchedules.layoutManager = LinearLayoutManager(requireContext())
        rvTeamSchedules.adapter = schedulesAdapter

        rvPanels.layoutManager = LinearLayoutManager(requireContext())
        rvPanels.adapter = panelsAdapter
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        tabBtnCriteria.setOnClickListener {
            viewModel.switchTab(0)
        }

        tabBtnTeams.setOnClickListener {
            viewModel.switchTab(1)
        }

        tabBtnPanels.setOnClickListener {
            viewModel.switchTab(2)
        }

        btnAddCriterion.setOnClickListener {
            showCriterionDialog(null)
        }

        btnScheduleTeam.setOnClickListener {
            showScheduleDialog(null)
        }

        btnCreatePanel.setOnClickListener {
            showPanelDialog(null)
        }

        btnPublishReview.setOnClickListener {
            viewModel.validateReview { validation ->
                showPublishValidationDialog(validation)
            }
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    state.reviewRound?.let { round ->
                        tvHeaderRoundName.text = round.name
                        tvHeaderRoundSubtitle.text = "${round.departmentName} • ${round.reviewStatus.displayName}"
                        tvInfoDates.text = "Timeline: ${round.formattedDateRange}"
                        tvInfoPeriod.text = round.academicPeriodName
                        tvInfoStatus.text = round.reviewStatus.displayName

                        btnPublishReview.visibility = if (round.isEditable) View.VISIBLE else View.GONE
                        btnAddCriterion.visibility = if (round.isEditable) View.VISIBLE else View.GONE
                        btnScheduleTeam.visibility = if (round.isEditable) View.VISIBLE else View.GONE
                        btnCreatePanel.visibility = if (round.isEditable) View.VISIBLE else View.GONE
                    }

                    // Tab visibility & styles
                    updateTabVisibility(state.activeTab)

                    // Criteria
                    tvTotalMaxMarks.text = "Total: ${state.totalMaxMarks.toInt()} Marks"
                    if (state.criteria.isEmpty() && !state.isLoading) {
                        tvEmptyCriteria.visibility = View.VISIBLE
                        rvCriteria.visibility = View.GONE
                    } else {
                        tvEmptyCriteria.visibility = View.GONE
                        rvCriteria.visibility = View.VISIBLE
                        criteriaAdapter.updateList(state.criteria, state.isDraft)
                    }

                    // Schedules
                    if (state.schedules.isEmpty() && !state.isLoading) {
                        tvEmptySchedules.visibility = View.VISIBLE
                        rvTeamSchedules.visibility = View.GONE
                    } else {
                        tvEmptySchedules.visibility = View.GONE
                        rvTeamSchedules.visibility = View.VISIBLE
                        schedulesAdapter.updateList(state.schedules, state.isDraft)
                    }

                    // Panels
                    if (state.panels.isEmpty() && !state.isLoading) {
                        tvEmptyPanels.visibility = View.VISIBLE
                        rvPanels.visibility = View.GONE
                    } else {
                        tvEmptyPanels.visibility = View.GONE
                        rvPanels.visibility = View.VISIBLE
                        panelsAdapter.updateList(state.panels, state.isDraft)
                    }

                    // Banners
                    if (!state.errorMessage.isNullOrBlank()) {
                        tvErrorBanner.visibility = View.VISIBLE
                        tvErrorBanner.text = state.errorMessage
                    } else {
                        tvErrorBanner.visibility = View.GONE
                    }

                    if (!state.successMessage.isNullOrBlank()) {
                        tvSuccessBanner.visibility = View.VISIBLE
                        tvSuccessBanner.text = state.successMessage
                    } else {
                        tvSuccessBanner.visibility = View.GONE
                    }
                }
            }
        }
    }

    private fun updateTabVisibility(activeTab: Int) {
        layoutTabCriteria.visibility = if (activeTab == 0) View.VISIBLE else View.GONE
        layoutTabTeams.visibility = if (activeTab == 1) View.VISIBLE else View.GONE
        layoutTabPanels.visibility = if (activeTab == 2) View.VISIBLE else View.GONE

        tabBtnCriteria.setBackgroundColor(if (activeTab == 0) ContextCompat.getColor(requireContext(), R.color.primary_warm_saffron) else ContextCompat.getColor(requireContext(), R.color.transparent))
        tabBtnCriteria.setTextColor(if (activeTab == 0) ContextCompat.getColor(requireContext(), R.color.card_surface) else ContextCompat.getColor(requireContext(), R.color.primary_text))

        tabBtnTeams.setBackgroundColor(if (activeTab == 1) ContextCompat.getColor(requireContext(), R.color.primary_warm_saffron) else ContextCompat.getColor(requireContext(), R.color.transparent))
        tabBtnTeams.setTextColor(if (activeTab == 1) ContextCompat.getColor(requireContext(), R.color.card_surface) else ContextCompat.getColor(requireContext(), R.color.primary_text))

        tabBtnPanels.setBackgroundColor(if (activeTab == 2) ContextCompat.getColor(requireContext(), R.color.primary_warm_saffron) else ContextCompat.getColor(requireContext(), R.color.transparent))
        tabBtnPanels.setTextColor(if (activeTab == 2) ContextCompat.getColor(requireContext(), R.color.card_surface) else ContextCompat.getColor(requireContext(), R.color.primary_text))
    }

    // ------------------------------------------------------------------------
    // Criteria Dialogs
    // ------------------------------------------------------------------------
    private fun showCriterionDialog(criterion: EvaluationCriterion?) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_edit_criterion, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_criterion_title)
        val etName = dialogView.findViewById<EditText>(R.id.et_criterion_name)
        val etMaxMarks = dialogView.findViewById<EditText>(R.id.et_criterion_max_marks)
        val etOrder = dialogView.findViewById<EditText>(R.id.et_criterion_order)
        val etDesc = dialogView.findViewById<EditText>(R.id.et_criterion_description)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_dialog_criterion_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_criterion_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_criterion_save)

        if (criterion != null) {
            tvTitle.text = "Edit Criterion"
            etName.setText(criterion.name)
            etMaxMarks.setText(criterion.maxMarks.toString())
            etOrder.setText(criterion.displayOrder.toString())
            etDesc.setText(criterion.description.orEmpty())
        } else {
            tvTitle.text = "Add Evaluation Criterion"
            val nextOrder = viewModel.uiState.value.criteria.size + 1
            etOrder.setText(nextOrder.toString())
            etMaxMarks.setText("10")
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val maxMarks = etMaxMarks.text.toString().toDoubleOrNull() ?: 0.0
            val order = etOrder.text.toString().toIntOrNull() ?: 1
            val desc = etDesc.text.toString().trim()

            if (name.isBlank()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Criterion name cannot be empty."
                return@setOnClickListener
            }
            if (maxMarks <= 0.0) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Maximum marks must be a positive number."
                return@setOnClickListener
            }

            viewModel.addOrEditCriterion(
                id = criterion?.id,
                name = name,
                description = desc,
                maxMarks = maxMarks,
                displayOrder = order,
                onSuccess = { dialog.dismiss() }
            )
        }

        dialog.show()
    }

    private fun confirmDeleteCriterion(criterion: EvaluationCriterion) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Criterion")
            .setMessage("Are you sure you want to remove \"${criterion.name}\"?")
            .setPositiveButton("Delete") { _, _ ->
                viewModel.deleteCriterion(criterion.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------------------
    // Team & Scheduling Dialogs
    // ------------------------------------------------------------------------
    private fun showScheduleDialog(schedule: ReviewTeamSchedule?) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_schedule_team, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_schedule_title)
        val spinnerTeam = dialogView.findViewById<Spinner>(R.id.spinner_select_team)
        val spinnerPanel = dialogView.findViewById<Spinner>(R.id.spinner_select_panel)
        val etDate = dialogView.findViewById<EditText>(R.id.et_schedule_date)
        val etStartTime = dialogView.findViewById<EditText>(R.id.et_schedule_start_time)
        val etEndTime = dialogView.findViewById<EditText>(R.id.et_schedule_end_time)
        val etLocation = dialogView.findViewById<EditText>(R.id.et_schedule_location)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_schedule_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_schedule_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_schedule_save)

        val state = viewModel.uiState.value
        val teams = state.eligibleTeams
        val panels = state.panels

        // Team Spinner items
        val teamLabels = mutableListOf("Select Team")
        teamLabels.addAll(teams.map { "${it.teamName} (${it.leaderName ?: "Student"})" })
        val teamAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, teamLabels)
        spinnerTeam.adapter = teamAdapter

        // Panel Spinner items
        val panelLabels = mutableListOf("Select Review Panel")
        panelLabels.addAll(panels.map { "${it.name} (${it.facultyMembers.size} Reviewers)" })
        val panelAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, panelLabels)
        spinnerPanel.adapter = panelAdapter

        val cal = Calendar.getInstance()
        etDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    etDate.setText(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth))
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        etStartTime.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, minute ->
                    etStartTime.setText(String.format(Locale.US, "%02d:%02d:00", hourOfDay, minute))
                },
                10, 0, true
            ).show()
        }

        etEndTime.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, minute ->
                    etEndTime.setText(String.format(Locale.US, "%02d:%02d:00", hourOfDay, minute))
                },
                10, 30, true
            ).show()
        }

        if (schedule != null) {
            tvTitle.text = "Edit Scheduled Slot"
            val teamIdx = teams.indexOfFirst { it.teamId == schedule.teamId }
            if (teamIdx >= 0) spinnerTeam.setSelection(teamIdx + 1)
            spinnerTeam.isEnabled = false

            val panelIdx = panels.indexOfFirst { it.id == schedule.panelId }
            if (panelIdx >= 0) spinnerPanel.setSelection(panelIdx + 1)

            etDate.setText(schedule.scheduledDate)
            etStartTime.setText(schedule.startTime)
            etEndTime.setText(schedule.endTime)
            etLocation.setText(schedule.location)
        } else {
            tvTitle.text = "Schedule Team Review"
            val round = state.reviewRound
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            etDate.setText(round?.startDate ?: todayStr)
            etStartTime.setText("10:00:00")
            etEndTime.setText("10:30:00")
            etLocation.setText("Seminar Hall A")
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val selectedTeamIdx = spinnerTeam.selectedItemPosition - 1
            if (selectedTeamIdx < 0 || selectedTeamIdx >= teams.size) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Please select an eligible team."
                return@setOnClickListener
            }
            val team = teams[selectedTeamIdx]

            val selectedPanelIdx = spinnerPanel.selectedItemPosition
            val panelId = if (selectedPanelIdx > 0 && selectedPanelIdx - 1 < panels.size) {
                panels[selectedPanelIdx - 1].id
            } else null

            val date = etDate.text.toString().trim()
            val start = etStartTime.text.toString().trim()
            val end = etEndTime.text.toString().trim()
            val loc = etLocation.text.toString().trim()

            if (panelId == null) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Please assign a review panel."
                return@setOnClickListener
            }
            if (date.isBlank() || start.isBlank() || end.isBlank()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Date, start time, and end time are required."
                return@setOnClickListener
            }
            if (end <= start) {
                tvError.visibility = View.VISIBLE
                tvError.text = "End time must be later than start time."
                return@setOnClickListener
            }
            if (loc.isBlank()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Location or room is required."
                return@setOnClickListener
            }

            viewModel.scheduleTeam(
                id = schedule?.id,
                teamId = team.teamId,
                panelId = panelId,
                scheduledDate = date,
                startTime = start,
                endTime = end,
                location = loc,
                onSuccess = { dialog.dismiss() }
            )
        }

        dialog.show()
    }

    private fun confirmRemoveTeam(schedule: ReviewTeamSchedule) {
        AlertDialog.Builder(requireContext())
            .setTitle("Remove Team from Review")
            .setMessage("Are you sure you want to remove team \"${schedule.teamName}\" from this review round?")
            .setPositiveButton("Remove") { _, _ ->
                viewModel.removeTeamFromReview(schedule.teamId)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------------------
    // Review Panel Dialogs
    // ------------------------------------------------------------------------
    private fun showPanelDialog(panel: ReviewPanel?) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_edit_panel, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_panel_title)
        val etName = dialogView.findViewById<EditText>(R.id.et_panel_name)
        val etDesc = dialogView.findViewById<EditText>(R.id.et_panel_description)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_dialog_panel_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_panel_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_panel_save)

        if (panel != null) {
            tvTitle.text = "Edit Review Panel"
            etName.setText(panel.name)
            etDesc.setText(panel.description.orEmpty())
        } else {
            tvTitle.text = "Create Review Panel"
            val nextNum = viewModel.uiState.value.panels.size + 1
            etName.setText("Panel $nextNum")
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val desc = etDesc.text.toString().trim()

            if (name.isBlank()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Panel name cannot be empty."
                return@setOnClickListener
            }

            viewModel.createOrEditPanel(
                id = panel?.id,
                name = name,
                description = desc,
                onSuccess = { dialog.dismiss() }
            )
        }

        dialog.show()
    }

    private fun showAssignFacultyDialog(panel: ReviewPanel) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_assign_faculty_to_panel, null)
        val spinnerFaculty = dialogView.findViewById<Spinner>(R.id.spinner_select_faculty)
        val rgRole = dialogView.findViewById<RadioGroup>(R.id.rg_faculty_role)
        val rbChair = dialogView.findViewById<RadioButton>(R.id.rb_role_chair)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_dialog_assign_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_assign_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_assign_save)

        val state = viewModel.uiState.value
        val faculty = state.availableFaculty

        val labels = faculty.map { "${it.facultyName} (${it.designation ?: "Faculty"})" }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, labels)
        spinnerFaculty.adapter = adapter

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val selectedIdx = spinnerFaculty.selectedItemPosition
            if (selectedIdx < 0 || selectedIdx >= faculty.size) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Please select an eligible faculty member."
                return@setOnClickListener
            }
            val selectedFaculty = faculty[selectedIdx]
            val role = if (rbChair.isChecked) "chair" else "reviewer"

            viewModel.assignFacultyToPanel(
                panelId = panel.id,
                facultyId = selectedFaculty.facultyId,
                role = role,
                onSuccess = { dialog.dismiss() }
            )
        }

        dialog.show()
    }

    private fun confirmDeletePanel(panel: ReviewPanel) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Review Panel")
            .setMessage("Are you sure you want to delete \"${panel.name}\"?")
            .setPositiveButton("Delete") { _, _ ->
                viewModel.deletePanel(panel.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmRemoveFaculty(panel: ReviewPanel, member: PanelFacultyMember) {
        AlertDialog.Builder(requireContext())
            .setTitle("Remove Reviewer")
            .setMessage("Remove faculty \"${member.facultyName}\" from ${panel.name}?")
            .setPositiveButton("Remove") { _, _ ->
                viewModel.removeFacultyFromPanel(panel.id, member.facultyId)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------------------
    // Publish Validation Dialog
    // ------------------------------------------------------------------------
    private fun showPublishValidationDialog(validation: ReviewRoundValidation) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_publish_validation_summary, null)
        val ivCheckCriteria = dialogView.findViewById<ImageView>(R.id.iv_check_criteria)
        val tvCheckCriteria = dialogView.findViewById<TextView>(R.id.tv_check_criteria)
        val ivCheckTeams = dialogView.findViewById<ImageView>(R.id.iv_check_teams)
        val tvCheckTeams = dialogView.findViewById<TextView>(R.id.tv_check_teams)
        val ivCheckPanels = dialogView.findViewById<ImageView>(R.id.iv_check_panels)
        val tvCheckPanels = dialogView.findViewById<TextView>(R.id.tv_check_panels)
        val ivCheckSlots = dialogView.findViewById<ImageView>(R.id.iv_check_slots)
        val tvCheckSlots = dialogView.findViewById<TextView>(R.id.tv_check_slots)

        val tvIssuesHeader = dialogView.findViewById<TextView>(R.id.tv_publish_issues_header)
        val tvIssuesList = dialogView.findViewById<TextView>(R.id.tv_publish_issues_list)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_publish_cancel)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_publish_confirm)

        // Criteria check
        if (validation.hasCriteria) {
            ivCheckCriteria.setColorFilter(ContextCompat.getColor(requireContext(), R.color.secondary_deep_olive))
            tvCheckCriteria.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_text))
        } else {
            ivCheckCriteria.setColorFilter(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
            tvCheckCriteria.setTextColor(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
        }

        // Teams check
        if (validation.hasAssignedTeams) {
            ivCheckTeams.setColorFilter(ContextCompat.getColor(requireContext(), R.color.secondary_deep_olive))
            tvCheckTeams.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_text))
        } else {
            ivCheckTeams.setColorFilter(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
            tvCheckTeams.setTextColor(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
        }

        // Panels check
        if (validation.hasConfiguredPanels) {
            ivCheckPanels.setColorFilter(ContextCompat.getColor(requireContext(), R.color.secondary_deep_olive))
            tvCheckPanels.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_text))
        } else {
            ivCheckPanels.setColorFilter(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
            tvCheckPanels.setTextColor(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
        }

        // Slots check
        if (validation.hasAllTeamsScheduled) {
            ivCheckSlots.setColorFilter(ContextCompat.getColor(requireContext(), R.color.secondary_deep_olive))
            tvCheckSlots.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_text))
        } else {
            ivCheckSlots.setColorFilter(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
            tvCheckSlots.setTextColor(ContextCompat.getColor(requireContext(), R.color.tertiary_terracotta))
        }

        // Issues & Conflicts
        val allIssues = validation.missingRequirements + validation.schedulingConflicts
        if (allIssues.isNotEmpty()) {
            tvIssuesHeader.visibility = View.VISIBLE
            tvIssuesList.visibility = View.VISIBLE
            tvIssuesList.text = allIssues.mapIndexed { idx, issue -> "${idx + 1}. $issue" }.joinToString("\n")
            btnConfirm.isEnabled = false
            btnConfirm.alpha = 0.5f
        } else {
            tvIssuesHeader.visibility = View.GONE
            tvIssuesList.visibility = View.GONE
            btnConfirm.isEnabled = true
            btnConfirm.alpha = 1.0f
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            viewModel.publishReview {
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    companion object {
        private const val ARG_REVIEW_ROUND_ID = "arg_review_round_id"

        fun newInstance(reviewRoundId: String): ReviewDetailsFragment {
            val fragment = ReviewDetailsFragment()
            val args = Bundle()
            args.putString(ARG_REVIEW_ROUND_ID, reviewRoundId)
            fragment.arguments = args
            return fragment
        }
    }
}
