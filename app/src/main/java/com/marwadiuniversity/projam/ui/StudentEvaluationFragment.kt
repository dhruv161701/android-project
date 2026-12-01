package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.marwadiuniversity.projam.data.SupabaseClientProvider
import com.marwadiuniversity.projam.databinding.FragmentStudentEvaluationBinding
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

class StudentEvaluationFragment : Fragment() {

    private var _binding: FragmentStudentEvaluationBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val scheduleId: String by lazy {
        arguments?.getString(ARG_SCHEDULE_ID) ?: ""
    }

    private val initialStudentId: String? by lazy {
        arguments?.getString(ARG_STUDENT_ID)
    }

    private val viewModel: StudentEvaluationViewModel by viewModels {
        val currentUserId = (authViewModel.uiState.value as? AuthUiState.FacultyPanel)?.user?.id
            ?: (authViewModel.uiState.value as? AuthUiState.ReviewPanelFaculty)?.user?.id
            ?: SupabaseClientProvider.client.auth.currentUserOrNull()?.id
        StudentEvaluationViewModel.Factory(
            context = requireContext(),
            scheduleId = scheduleId,
            initialStudentId = initialStudentId,
            currentFacultyId = currentUserId
        )
    }

    private lateinit var criteriaAdapter: CriterionMarksAdapter
    private var commentsWatcher: TextWatcher? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStudentEvaluationBinding.inflate(inflater, container, false)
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
        criteriaAdapter = CriterionMarksAdapter(
            isReadOnly = false,
            onMarkChanged = { criterionId, text ->
                viewModel.updateMark(criterionId, text)
            }
        )
        binding.rvCriteriaInputs.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = criteriaAdapter
        }
    }

    private fun setupListeners() {
        binding.btnPrevStudent.setOnClickListener {
            viewModel.previousStudent()
        }

        binding.btnNextStudent.setOnClickListener {
            viewModel.nextStudent()
        }

        binding.btnSaveDraft.setOnClickListener {
            viewModel.saveDraft()
        }

        binding.btnSubmitEvaluation.setOnClickListener {
            showSubmitConfirmationDialog()
        }

        commentsWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.updateComments(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        binding.etStudentComments.addTextChangedListener(commentsWatcher)
    }

    private fun showSubmitConfirmationDialog() {
        val currentStudent = viewModel.uiState.value.currentStudent
        val studentName = currentStudent?.studentName ?: "this student"
        val totalMarks = viewModel.uiState.value.totalObtainedMarks
        val maxMarks = viewModel.uiState.value.totalMaxMarks
        val pct = "%.1f".format(viewModel.uiState.value.percentage)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Submit Final Evaluation?")
            .setMessage("Are you sure you want to finalize evaluation for $studentName?\n\nScore: $totalMarks / $maxMarks ($pct%)\n\nNote: Once submitted, marks are final and locked.")
            .setPositiveButton("Submit Now") { _, _ ->
                viewModel.submitEvaluation()
            }
            .setNegativeButton("Cancel", null)
            .show()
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

    private fun renderState(state: StudentEvaluationUiState) {
        binding.progressBar.visibility = if (state.isLoading || state.isSavingDraft || state.isSubmitting) {
            View.VISIBLE
        } else View.GONE

        binding.toolbar.subtitle = "${state.teamName} • ${state.reviewName}"

        // Stepper
        val student = state.currentStudent
        if (student != null) {
            binding.tvEvalStudentName.text = student.studentName
            binding.ivEvalLeaderStar.visibility = if (student.isLeader) View.VISIBLE else View.GONE
            binding.tvEvalStudentStepper.text = "Student ${state.currentStudentIndex + 1} of ${state.students.size}"
        }

        binding.btnPrevStudent.isEnabled = state.hasPreviousStudent
        binding.btnPrevStudent.alpha = if (state.hasPreviousStudent) 1.0f else 0.4f
        binding.btnNextStudent.isEnabled = state.hasNextStudent
        binding.btnNextStudent.alpha = if (state.hasNextStudent) 1.0f else 0.4f

        // Live Scores
        val scoreStr = "%.1f".format(state.totalObtainedMarks)
        val maxStr = "%.1f".format(state.totalMaxMarks)
        val pctStr = "%.1f".format(state.percentage)
        binding.tvLiveScore.text = "$scoreStr / $maxStr"
        binding.tvLivePercentage.text = "$pctStr%"

        // Immutability locking / Observation mode / Date locking
        val isDateLocked = !state.canEvaluate && !state.isGuide
        val isLocked = state.isSubmitted || state.isGuide || isDateLocked

        if (state.isGuide) {
            binding.cardObserverBanner.visibility = View.VISIBLE
            binding.cardLockedBanner.visibility = View.GONE
            binding.layoutActionButtons.visibility = View.GONE
            binding.tilStudentComments.isEnabled = false
        } else if (state.isSubmitted) {
            binding.cardObserverBanner.visibility = View.GONE
            binding.cardLockedBanner.visibility = View.VISIBLE
            val ts = state.submittedAt?.take(16)?.replace("T", " ") ?: "Finalized"
            binding.tvSubmittedTimestamp.text = "Finalized at $ts. Marks are locked and immutable."
            binding.layoutActionButtons.visibility = View.GONE
            binding.tilStudentComments.isEnabled = false
        } else if (isDateLocked) {
            binding.cardObserverBanner.visibility = View.GONE
            binding.cardLockedBanner.visibility = View.VISIBLE
            binding.tvSubmittedTimestamp.text = "Review is scheduled for another date. Marks input is only permitted on the scheduled review date."
            binding.layoutActionButtons.visibility = View.GONE
            binding.tilStudentComments.isEnabled = false
        } else {
            binding.cardObserverBanner.visibility = View.GONE
            binding.cardLockedBanner.visibility = View.GONE
            binding.layoutActionButtons.visibility = View.VISIBLE
            binding.tilStudentComments.isEnabled = true
            binding.btnSaveDraft.isEnabled = !state.isSavingDraft && !state.isSubmitting
            binding.btnSubmitEvaluation.isEnabled = !state.isSavingDraft && !state.isSubmitting
        }

        // Comments field
        if (binding.etStudentComments.text.toString() != state.comments) {
            binding.etStudentComments.setText(state.comments)
        }

        // Criteria RecyclerView
        criteriaAdapter.submitList(state.criteriaMarks, readOnly = isLocked)

        // Error banner
        if (!state.validationError.isNullOrBlank()) {
            binding.tvEvaluationError.visibility = View.VISIBLE
            binding.tvEvaluationError.text = state.validationError
        } else if (!state.errorMessage.isNullOrBlank()) {
            binding.tvEvaluationError.visibility = View.VISIBLE
            binding.tvEvaluationError.text = state.errorMessage
        } else {
            binding.tvEvaluationError.visibility = View.GONE
        }

        // Success toast
        if (!state.userSuccessMessage.isNullOrBlank()) {
            Toast.makeText(requireContext(), state.userSuccessMessage, Toast.LENGTH_SHORT).show()
            viewModel.dismissMessages()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        commentsWatcher?.let { binding.etStudentComments.removeTextChangedListener(it) }
        _binding = null
    }

    companion object {
        private const val ARG_SCHEDULE_ID = "arg_schedule_id"
        private const val ARG_STUDENT_ID = "arg_student_id"

        fun newInstance(scheduleId: String, studentId: String? = null): StudentEvaluationFragment {
            return StudentEvaluationFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_SCHEDULE_ID, scheduleId)
                    putString(ARG_STUDENT_ID, studentId)
                }
            }
        }
    }
}
