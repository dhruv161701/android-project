package com.marwadiuniversity.projam.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentMeetingRecordsBinding
import com.marwadiuniversity.projam.model.MeetingRecord
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MeetingRecordsFragment : Fragment() {

    private var _binding: FragmentMeetingRecordsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MeetingRecordsViewModel by viewModels {
        MeetingRecordsViewModel.Factory(requireContext())
    }

    private lateinit var adapter: MeetingRecordsAdapter
    private var teamId: String = ""
    private var teamName: String = ""
    private var projectTitle: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        teamId = arguments?.getString(ARG_TEAM_ID).orEmpty()
        teamName = arguments?.getString(ARG_TEAM_NAME).orEmpty()
        projectTitle = arguments?.getString(ARG_PROJECT_TITLE).orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMeetingRecordsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackMeetingRecords.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnAddMeetingTop.setOnClickListener {
            showCreateOrEditDialog()
        }

        setupRecyclerView()

        viewModel.init(teamId, teamName, projectTitle)

        observeViewModel()
    }

    private fun setupRecyclerView() {
        adapter = MeetingRecordsAdapter(
            isFacultyGuide = false,
            onEditClicked = { record ->
                showCreateOrEditDialog(record)
            },
            onDeleteClicked = { record ->
                confirmDeleteDialog(record)
            }
        )

        binding.rvMeetingRecordsList.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@MeetingRecordsFragment.adapter
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: MeetingRecordsUiState) {
        binding.progressMeetingRecords.isVisible = state.isLoading

        state.actionSuccessMessage?.let { msg ->
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
            viewModel.clearMessages()
        }

        state.errorMessage?.let { err ->
            Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
            viewModel.clearMessages()
        }

        // Subtitle
        val sub = buildString {
            if (state.teamName.isNotBlank()) append(state.teamName)
            if (state.projectTitle.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(state.projectTitle)
            }
        }
        binding.tvMeetingRecordsSubtitle.text = sub.ifBlank { "Team Meeting History" }

        // Role-based Add button
        binding.btnAddMeetingTop.isVisible = state.isFacultyGuide
        adapter.isFacultyGuide = state.isFacultyGuide

        // List & Empty state
        adapter.submitList(state.meetingRecords)
        val isEmpty = state.meetingRecords.isEmpty() && !state.isLoading
        binding.layoutEmptyMeetingRecords.isVisible = isEmpty
        binding.rvMeetingRecordsList.isVisible = !isEmpty

        if (!state.isFacultyGuide) {
            binding.tvEmptyMeetingSubtext.text = "No meeting records have been logged by your assigned faculty guide yet."
        } else {
            binding.tvEmptyMeetingSubtext.text = "Log discussion summaries and milestone reviews with this team here."
        }
    }

    private fun showCreateOrEditDialog(recordToEdit: MeetingRecord? = null) {
        val dialog = BottomSheetDialog(requireContext())
        val dialogView = layoutInflater.inflate(R.layout.dialog_create_edit_meeting, null)
        dialog.setContentView(dialogView)

        val tvTitle = dialogView.findViewById<android.widget.TextView>(R.id.tv_dialog_meeting_title)
        val tvSubtitle = dialogView.findViewById<android.widget.TextView>(R.id.tv_dialog_meeting_subtitle)
        val btnDate = dialogView.findViewById<MaterialButton>(R.id.btn_pick_meeting_date)
        val btnTime = dialogView.findViewById<MaterialButton>(R.id.btn_pick_meeting_time)
        val etNotes = dialogView.findViewById<TextInputEditText>(R.id.et_meeting_notes)
        val tilNotes = dialogView.findViewById<TextInputLayout>(R.id.til_meeting_notes)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_meeting_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_meeting_save)

        val calendar = Calendar.getInstance()

        if (recordToEdit != null) {
            tvTitle.text = "Edit Meeting Record"
            tvSubtitle.text = "Update meeting notes or timing for ${teamName.ifBlank { "this team" }}"
            btnSave.text = "Update Record"
            etNotes.setText(recordToEdit.notes)

            try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val cleaned = recordToEdit.meetingDate.take(19)
                val parsed = inputFormat.parse(cleaned)
                if (parsed != null) calendar.time = parsed
            } catch (_: Exception) {}
        } else {
            tvTitle.text = "Add Meeting Record"
            tvSubtitle.text = "Record formal review discussion with ${teamName.ifBlank { "this team" }}"
            btnSave.text = "Save Record"
        }

        fun updateDateTimeButtons() {
            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            btnDate.text = dateFormat.format(calendar.time)

            val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
            btnTime.text = timeFormat.format(calendar.time)
        }

        updateDateTimeButtons()

        btnDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    calendar.set(Calendar.YEAR, year)
                    calendar.set(Calendar.MONTH, month)
                    calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    updateDateTimeButtons()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        btnTime.setOnClickListener {
            TimePickerDialog(
                requireContext(),
                { _, hourOfDay, minute ->
                    calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    calendar.set(Calendar.MINUTE, minute)
                    updateDateTimeButtons()
                },
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                false
            ).show()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val notes = etNotes.text?.toString()?.trim().orEmpty()
            if (notes.isEmpty()) {
                tilNotes.error = "Meeting notes cannot be empty."
                return@setOnClickListener
            }
            tilNotes.error = null

            // Format to UTC ISO 8601 string
            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val isoTimestamp = isoFormat.format(calendar.time)

            if (recordToEdit != null) {
                viewModel.updateMeetingRecord(recordToEdit.id, isoTimestamp, notes)
            } else {
                viewModel.createMeetingRecord(isoTimestamp, notes)
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun confirmDeleteDialog(record: MeetingRecord) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Meeting Record")
            .setMessage("Are you sure you want to delete the meeting record from ${record.formattedDate}? This cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                viewModel.deleteMeetingRecord(record.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_TEAM_ID = "arg_team_id"
        private const val ARG_TEAM_NAME = "arg_team_name"
        private const val ARG_PROJECT_TITLE = "arg_project_title"

        fun newInstance(
            teamId: String,
            teamName: String = "",
            projectTitle: String = ""
        ) = MeetingRecordsFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_TEAM_ID, teamId)
                putString(ARG_TEAM_NAME, teamName)
                putString(ARG_PROJECT_TITLE, projectTitle)
            }
        }
    }
}
