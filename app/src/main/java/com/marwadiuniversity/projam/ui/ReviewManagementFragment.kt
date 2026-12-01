package com.marwadiuniversity.projam.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ReviewRound
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class ReviewManagementFragment : Fragment() {

    private val viewModel: ReviewDashboardViewModel by viewModels {
        ReviewDashboardViewModel.Factory(requireContext())
    }

    private lateinit var btnBack: ImageButton
    private lateinit var btnRefreshReviews: ImageButton
    private lateinit var btnAddReview: MaterialButton
    private lateinit var progressLoading: ProgressBar
    private lateinit var tvErrorBanner: TextView
    private lateinit var tvSuccessBanner: TextView

    private lateinit var tvStatTotalRounds: TextView
    private lateinit var tvStatDraftRounds: TextView
    private lateinit var tvStatPublishedRounds: TextView
    private lateinit var tvStatScheduledRounds: TextView
    private lateinit var tvStatCompletedRounds: TextView
    private lateinit var tvStatUpcomingTeams: TextView

    private lateinit var etSearchReviews: EditText
    private lateinit var chipGroupStatus: ChipGroup
    private lateinit var rvReviewRounds: RecyclerView
    private lateinit var tvEmptyReviews: TextView

    private val reviewsAdapter = ReviewRoundsAdapter(
        onOpenDetails = { round ->
            openReviewDetails(round.id)
        },
        onEdit = { round ->
            showCreateEditRoundDialog(round)
        },
        onCancel = { round ->
            confirmCancelRound(round)
        }
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_review_management, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        btnBack = view.findViewById(R.id.btn_back)
        btnRefreshReviews = view.findViewById(R.id.btn_refresh_reviews)
        btnAddReview = view.findViewById(R.id.btn_add_review)
        progressLoading = view.findViewById(R.id.progress_loading)
        tvErrorBanner = view.findViewById(R.id.tv_error_banner)
        tvSuccessBanner = view.findViewById(R.id.tv_success_banner)

        tvStatTotalRounds = view.findViewById(R.id.tv_stat_total_rounds)
        tvStatDraftRounds = view.findViewById(R.id.tv_stat_draft_rounds)
        tvStatPublishedRounds = view.findViewById(R.id.tv_stat_published_rounds)
        tvStatScheduledRounds = view.findViewById(R.id.tv_stat_scheduled_rounds)
        tvStatCompletedRounds = view.findViewById(R.id.tv_stat_completed_rounds)
        tvStatUpcomingTeams = view.findViewById(R.id.tv_stat_upcoming_teams)

        etSearchReviews = view.findViewById(R.id.et_search_reviews)
        chipGroupStatus = view.findViewById(R.id.chip_group_status)
        rvReviewRounds = view.findViewById(R.id.rv_review_rounds)
        tvEmptyReviews = view.findViewById(R.id.tv_empty_reviews)

        rvReviewRounds.layoutManager = LinearLayoutManager(requireContext())
        rvReviewRounds.adapter = reviewsAdapter
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnRefreshReviews.setOnClickListener {
            viewModel.loadReviews()
        }

        btnAddReview.setOnClickListener {
            showCreateEditRoundDialog(null)
        }

        etSearchReviews.doAfterTextChanged { text ->
            viewModel.searchReviews(text?.toString().orEmpty())
        }

        chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                val status = when (checkedIds.first()) {
                    R.id.chip_status_draft -> "draft"
                    R.id.chip_status_published -> "published"
                    R.id.chip_status_in_progress -> "in_progress"
                    R.id.chip_status_completed -> "completed"
                    R.id.chip_status_cancelled -> "cancelled"
                    else -> "all"
                }
                viewModel.filterByStatus(status)
            }
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    // Stats
                    tvStatTotalRounds.text = state.stats.totalReviewRounds.toString()
                    tvStatDraftRounds.text = state.stats.draftReviewRounds.toString()
                    tvStatPublishedRounds.text = state.stats.publishedReviewRounds.toString()
                    tvStatScheduledRounds.text = state.stats.scheduledReviewRounds.toString()
                    tvStatCompletedRounds.text = state.stats.completedReviewRounds.toString()
                    tvStatUpcomingTeams.text = state.stats.totalTeamsAssignedUpcoming.toString()

                    // Rounds
                    if (state.reviewRounds.isEmpty() && !state.isLoading) {
                        tvEmptyReviews.visibility = View.VISIBLE
                        rvReviewRounds.visibility = View.GONE
                    } else {
                        tvEmptyReviews.visibility = View.GONE
                        rvReviewRounds.visibility = View.VISIBLE
                        reviewsAdapter.updateList(state.reviewRounds)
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

    private fun openReviewDetails(reviewRoundId: String) {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, ReviewDetailsFragment.newInstance(reviewRoundId))
            .addToBackStack(null)
            .commit()
    }

    private fun showCreateEditRoundDialog(round: ReviewRound?) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_edit_review_round, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_title)
        val etName = dialogView.findViewById<EditText>(R.id.et_dialog_review_name)
        val etNumber = dialogView.findViewById<EditText>(R.id.et_dialog_review_number)
        val etDept = dialogView.findViewById<EditText>(R.id.et_dialog_department)
        val etPeriod = dialogView.findViewById<EditText>(R.id.et_dialog_academic_period)
        val etStartDate = dialogView.findViewById<EditText>(R.id.et_dialog_start_date)
        val etEndDate = dialogView.findViewById<EditText>(R.id.et_dialog_end_date)
        val etDescription = dialogView.findViewById<EditText>(R.id.et_dialog_review_description)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_dialog_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_save_draft)

        val cal = Calendar.getInstance()

        etStartDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    val formatted = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                    etStartDate.setText(formatted)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        etEndDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    val formatted = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                    etEndDate.setText(formatted)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        val state = viewModel.uiState.value
        val defaultDept = state.departments.firstOrNull()
        val defaultPeriod = state.selectedAcademicPeriod ?: state.academicPeriods.firstOrNull()

        if (round != null) {
            tvTitle.text = "Edit Review Round"
            etName.setText(round.name)
            etNumber.setText(round.reviewNumber.toString())
            etDept.setText(round.departmentName)
            etPeriod.setText(round.academicPeriodName)
            etStartDate.setText(round.startDate)
            etEndDate.setText(round.endDate)
            etDescription.setText(round.description.orEmpty())
        } else {
            tvTitle.text = "Create Review Round"
            etDept.setText(defaultDept?.name ?: "Computer Engineering")
            etPeriod.setText(defaultPeriod?.name ?: "2025-26 Even Semester")
            etStartDate.setText("2026-03-10")
            etEndDate.setText("2026-03-12")
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val number = etNumber.text.toString().toIntOrNull() ?: 1
            val startDate = etStartDate.text.toString().trim()
            val endDate = etEndDate.text.toString().trim()
            val description = etDescription.text.toString().trim()

            if (name.isBlank()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Review name is required."
                return@setOnClickListener
            }
            if (number <= 0) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Review number must be greater than zero."
                return@setOnClickListener
            }
            if (startDate.isBlank() || endDate.isBlank()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Start and End dates are required."
                return@setOnClickListener
            }
            if (endDate < startDate) {
                tvError.visibility = View.VISIBLE
                tvError.text = "End date cannot be earlier than start date."
                return@setOnClickListener
            }

            viewModel.createOrEditReviewRound(
                id = round?.id,
                departmentId = round?.departmentId ?: defaultDept?.id,
                academicPeriodId = round?.academicPeriodId ?: defaultPeriod?.id,
                name = name,
                description = description,
                reviewNumber = number,
                startDate = startDate,
                endDate = endDate,
                onSuccess = {
                    dialog.dismiss()
                }
            )
        }

        dialog.show()
    }

    private fun confirmCancelRound(round: ReviewRound) {
        AlertDialog.Builder(requireContext())
            .setTitle("Cancel Review Round")
            .setMessage("Are you sure you want to cancel \"${round.name}\"? This will cancel all scheduled team review sessions for this round.")
            .setPositiveButton("Yes, Cancel") { _, _ ->
                viewModel.cancelReviewRound(round.id, reason = "Cancelled by HOD") {
                    // Refreshed
                }
            }
            .setNegativeButton("No", null)
            .show()
    }

    companion object {
        fun newInstance(): ReviewManagementFragment = ReviewManagementFragment()
    }
}
