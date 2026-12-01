package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.data.SupabaseClientProvider
import com.marwadiuniversity.projam.databinding.FragmentReviewSessionDetailsBinding
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.ReviewSessionDetails
import com.marwadiuniversity.projam.model.SessionStudentItem
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

class ReviewSessionDetailsFragment : Fragment() {

    private var _binding: FragmentReviewSessionDetailsBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val scheduleId: String by lazy {
        arguments?.getString(ARG_SCHEDULE_ID) ?: ""
    }

    private val viewModel: ReviewSessionDetailsViewModel by viewModels {
        val currentUserId = (authViewModel.uiState.value as? AuthUiState.FacultyPanel)?.user?.id
            ?: (authViewModel.uiState.value as? AuthUiState.ReviewPanelFaculty)?.user?.id
            ?: SupabaseClientProvider.client.auth.currentUserOrNull()?.id
        ReviewSessionDetailsViewModel.Factory(requireContext(), scheduleId, currentUserId)
    }

    private lateinit var studentsAdapter: SessionStudentsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReviewSessionDetailsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerView()
        setupListeners()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

    private fun setupRecyclerView() {
        studentsAdapter = SessionStudentsAdapter { student ->
            openStudentEvaluation(student)
        }
        binding.rvSessionStudents.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = studentsAdapter
        }
    }

    private fun setupListeners() {
        binding.btnViewSummary.setOnClickListener {
            openReviewSummary()
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: ReviewSessionDetailsUiState) {
        when (state) {
            is ReviewSessionDetailsUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.cardGuideConflict.visibility = View.GONE
            }
            is ReviewSessionDetailsUiState.GuideConflict -> {
                binding.progressBar.visibility = View.GONE
                binding.cardGuideConflict.visibility = View.VISIBLE
                binding.tvConflictMessage.text = state.message
                binding.rvSessionStudents.visibility = View.GONE
                binding.btnViewSummary.visibility = View.GONE
            }
            is ReviewSessionDetailsUiState.Success -> {
                binding.progressBar.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                val details = state.details

                if (details.isGuide) {
                    binding.cardGuideConflict.visibility = View.VISIBLE
                    binding.cardGuideConflict.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.warning_background))
                    binding.cardGuideConflict.strokeColor = ContextCompat.getColor(requireContext(), R.color.warning)
                    binding.tvConflictTitle.text = "Guide Only Cannot Take Review"
                    binding.tvConflictTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.warning))
                    val otherReviewer = details.panelFaculty.firstOrNull { !it.isSelf }?.facultyName
                    val partnerNote = if (!otherReviewer.isNullOrBlank()) "Marks must be entered by your review partner ($otherReviewer)." else "Marks must be entered by an independent reviewer."
                    binding.tvConflictMessage.text = "Guide only can not take review. You are the assigned project guide for ${details.teamName}. Under academic review integrity rules, guides cannot evaluate or submit marks for their own guided team. $partnerNote"
                } else {
                    binding.cardGuideConflict.visibility = View.GONE
                }

                binding.rvSessionStudents.visibility = View.VISIBLE
                binding.btnViewSummary.visibility = View.VISIBLE
                studentsAdapter.setGuideMode(details.isGuide)

                bindDetails(details)
            }
            is ReviewSessionDetailsUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                binding.cardGuideConflict.visibility = View.VISIBLE
                binding.tvConflictMessage.text = state.message
            }
        }
    }

    private fun bindDetails(details: ReviewSessionDetails) {
        binding.toolbar.subtitle = details.teamName
        binding.tvDetailReviewBadge.text = "${details.reviewName} • Round ${details.reviewNumber}"
        binding.tvDetailTeamName.text = details.teamName
        binding.tvDetailProjectTitle.text = details.projectTitle ?: "No Project Title"
        binding.tvDetailProjectDesc.text = details.projectDescription ?: "No description provided."
        binding.tvDetailGuideName.text = details.guideName ?: "Not Assigned"

        // Schedule & venue
        val dateStr = details.scheduledDate ?: "Date TBD"
        val timeStr = if (!details.startTime.isNullOrBlank() && !details.endTime.isNullOrBlank()) {
            "${details.startTime.take(5)} - ${details.endTime.take(5)}"
        } else "Time TBD"
        binding.tvDetailDateTime.text = "$dateStr • $timeStr"
        binding.tvDetailLocation.text = details.location ?: "Venue TBD"

        // Panel members
        val memberNames = details.panelFaculty.joinToString(", ") { member ->
            val roleSuffix = if (member.isChair) " (Chair)" else if (member.isSelf) " (You)" else ""
            "${member.facultyName}$roleSuffix"
        }
        binding.tvDetailPanelMembers.text = "${details.panelName}: $memberNames"

        // Criteria rubric summary
        binding.tvTotalMaxMarks.text = "Total: ${details.totalMaxMarks.toInt()} Marks"
        populateCriteriaList(details.criteria)

        // Students list
        val submittedCount = details.students.count { it.status == com.marwadiuniversity.projam.model.EvaluationStatus.SUBMITTED }
        binding.tvStudentsEvalProgress.text = "$submittedCount of ${details.students.size} Submitted"
        studentsAdapter.submitList(details.students)
    }

    private fun populateCriteriaList(criteria: List<EvaluationCriterion>) {
        binding.layoutCriteriaList.removeAllViews()
        val context = requireContext()

        criteria.forEachIndexed { index, criterion ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = if (index > 0) 6 else 0
                }
            }

            val nameView = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${index + 1}. ${criterion.name}"
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.primary_text))
            }

            val marksView = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = "Max: ${criterion.maxMarks.toInt()}"
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.primary_warm_saffron))
            }

            row.addView(nameView)
            row.addView(marksView)
            binding.layoutCriteriaList.addView(row)
        }
    }

    private fun openStudentEvaluation(student: SessionStudentItem) {
        val fragment = StudentEvaluationFragment.newInstance(scheduleId, student.studentId)
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun openReviewSummary() {
        val fragment = ReviewSummaryFragment.newInstance(scheduleId)
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SCHEDULE_ID = "arg_schedule_id"

        fun newInstance(scheduleId: String): ReviewSessionDetailsFragment {
            return ReviewSessionDetailsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_SCHEDULE_ID, scheduleId)
                }
            }
        }
    }
}
