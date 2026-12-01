package com.marwadiuniversity.projam.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.AcademicPeriod
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class AcademicPeriodFragment : Fragment() {

    private val viewModel: AcademicPeriodViewModel by viewModels {
        AcademicPeriodViewModel.Factory(requireContext())
    }

    private lateinit var btnBack: ImageButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnAddPeriod: MaterialButton
    private lateinit var progressLoading: ProgressBar
    private lateinit var tvNotificationBanner: TextView
    private lateinit var rvAcademicPeriods: RecyclerView
    private lateinit var tvEmptyPeriods: TextView

    private lateinit var adapter: AcademicPeriodsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_academic_period, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        btnBack = view.findViewById(R.id.btn_back)
        btnRefresh = view.findViewById(R.id.btn_refresh_periods)
        btnAddPeriod = view.findViewById(R.id.btn_add_period)
        progressLoading = view.findViewById(R.id.progress_loading)
        tvNotificationBanner = view.findViewById(R.id.tv_notification_banner)
        rvAcademicPeriods = view.findViewById(R.id.rv_academic_periods)
        tvEmptyPeriods = view.findViewById(R.id.tv_empty_periods)

        adapter = AcademicPeriodsAdapter(
            onEditClick = { period ->
                viewModel.openEditDialog(period)
                showPeriodDialog(period)
            },
            onSetActiveClick = { period ->
                viewModel.activatePeriod(period)
            }
        )
        rvAcademicPeriods.layoutManager = LinearLayoutManager(requireContext())
        rvAcademicPeriods.adapter = adapter
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnRefresh.setOnClickListener {
            viewModel.loadAcademicPeriods()
        }

        btnAddPeriod.setOnClickListener {
            viewModel.openCreateDialog()
            showPeriodDialog(null)
        }
    }

    private fun showPeriodDialog(period: AcademicPeriod?) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_edit_academic_period, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_period_dialog_title)
        val etName = dialogView.findViewById<EditText>(R.id.et_period_name)
        val etCode = dialogView.findViewById<EditText>(R.id.et_period_code)
        val etStartDate = dialogView.findViewById<EditText>(R.id.et_period_start_date)
        val etEndDate = dialogView.findViewById<EditText>(R.id.et_period_end_date)
        val switchActive = dialogView.findViewById<MaterialSwitch>(R.id.switch_period_active)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_period_dialog_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_period_dialog_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_period_dialog_save)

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

        if (period != null) {
            tvTitle.text = "Edit Academic Period"
            etName.setText(period.name)
            etCode.setText(period.code)
            etStartDate.setText(period.startDate)
            etEndDate.setText(period.endDate)
            switchActive.isChecked = period.isActive
            btnSave.text = "Update Period"
        } else {
            tvTitle.text = "Create Academic Period"
            switchActive.isChecked = false
            btnSave.text = "Save Period"
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val name = etName.text?.toString().orEmpty().trim()
            val code = etCode.text?.toString().orEmpty().trim()
            val startDate = etStartDate.text?.toString().orEmpty().trim()
            val endDate = etEndDate.text?.toString().orEmpty().trim()
            val isActive = switchActive.isChecked

            if (name.isEmpty()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Academic period name is required."
                return@setOnClickListener
            }
            if (code.isEmpty()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Period code is required."
                return@setOnClickListener
            }
            if (startDate.isEmpty() || endDate.isEmpty()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Start date and end date are required."
                return@setOnClickListener
            }
            if (endDate < startDate) {
                tvError.visibility = View.VISIBLE
                tvError.text = "End date must be on or after start date."
                return@setOnClickListener
            }

            viewModel.saveAcademicPeriod(name, code, startDate, endDate, isActive)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    adapter.updateList(state.periods)

                    if (state.periods.isEmpty() && !state.isLoading) {
                        tvEmptyPeriods.visibility = View.VISIBLE
                    } else {
                        tvEmptyPeriods.visibility = View.GONE
                    }

                    when {
                        !state.actionSuccessMessage.isNullOrBlank() -> {
                            tvNotificationBanner.visibility = View.VISIBLE
                            tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_success)
                            tvNotificationBanner.setTextColor(0xFF3F5F45.toInt())
                            tvNotificationBanner.text = state.actionSuccessMessage
                        }
                        !state.errorMessage.isNullOrBlank() -> {
                            tvNotificationBanner.visibility = View.VISIBLE
                            tvNotificationBanner.setBackgroundResource(R.drawable.bg_banner_error)
                            tvNotificationBanner.setTextColor(0xFFB85C38.toInt())
                            tvNotificationBanner.text = state.errorMessage
                        }
                        else -> {
                            tvNotificationBanner.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun newInstance(): AcademicPeriodFragment = AcademicPeriodFragment()
    }
}
