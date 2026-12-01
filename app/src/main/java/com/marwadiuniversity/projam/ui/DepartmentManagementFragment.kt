package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
import com.marwadiuniversity.projam.model.Department
import kotlinx.coroutines.launch

class DepartmentManagementFragment : Fragment() {

    private val viewModel: DepartmentManagementViewModel by viewModels {
        DepartmentManagementViewModel.Factory(requireContext())
    }

    private lateinit var btnBack: ImageButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnAddDepartment: MaterialButton
    private lateinit var progressLoading: ProgressBar
    private lateinit var etSearchDepartments: EditText
    private lateinit var tvNotificationBanner: TextView
    private lateinit var rvDepartments: RecyclerView
    private lateinit var tvEmptyDepartments: TextView

    private lateinit var adapter: DepartmentsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_department_management, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        btnBack = view.findViewById(R.id.btn_back)
        btnRefresh = view.findViewById(R.id.btn_refresh_departments)
        btnAddDepartment = view.findViewById(R.id.btn_add_department)
        progressLoading = view.findViewById(R.id.progress_loading)
        etSearchDepartments = view.findViewById(R.id.et_search_departments)
        tvNotificationBanner = view.findViewById(R.id.tv_notification_banner)
        rvDepartments = view.findViewById(R.id.rv_departments)
        tvEmptyDepartments = view.findViewById(R.id.tv_empty_departments)

        adapter = DepartmentsAdapter(
            onEditClick = { dept ->
                viewModel.openEditDialog(dept)
                showDepartmentDialog(dept)
            },
            onToggleStatusClick = { dept ->
                viewModel.toggleDepartmentActive(dept)
            }
        )
        rvDepartments.layoutManager = LinearLayoutManager(requireContext())
        rvDepartments.adapter = adapter
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnRefresh.setOnClickListener {
            viewModel.loadDepartments()
        }

        btnAddDepartment.setOnClickListener {
            viewModel.openCreateDialog()
            showDepartmentDialog(null)
        }

        etSearchDepartments.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                viewModel.searchDepartments(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun showDepartmentDialog(department: Department?) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_edit_department, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_dialog_title)
        val etCode = dialogView.findViewById<EditText>(R.id.et_department_code)
        val etName = dialogView.findViewById<EditText>(R.id.et_department_name)
        val etDesc = dialogView.findViewById<EditText>(R.id.et_department_description)
        val switchActive = dialogView.findViewById<MaterialSwitch>(R.id.switch_is_active)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_dialog_error)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_cancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btn_dialog_save)

        if (department != null) {
            tvTitle.text = "Edit Department"
            etCode.setText(department.code)
            etCode.isEnabled = false // Code shouldn't be mutated to prevent broken references
            etName.setText(department.name)
            etDesc.setText(department.description.orEmpty())
            switchActive.isChecked = department.isActive
            btnSave.text = "Update"
        } else {
            tvTitle.text = "Create Department"
            switchActive.isChecked = true
            btnSave.text = "Save"
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val code = etCode.text?.toString().orEmpty().trim()
            val name = etName.text?.toString().orEmpty().trim()
            val desc = etDesc.text?.toString().orEmpty().trim()
            val isActive = switchActive.isChecked

            if (code.isEmpty()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Department code is required."
                return@setOnClickListener
            }
            if (name.isEmpty()) {
                tvError.visibility = View.VISIBLE
                tvError.text = "Department name is required."
                return@setOnClickListener
            }

            viewModel.saveDepartment(code, name, desc.ifBlank { null }, isActive)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    adapter.updateList(state.filteredDepartments)

                    if (state.filteredDepartments.isEmpty() && !state.isLoading) {
                        tvEmptyDepartments.visibility = View.VISIBLE
                    } else {
                        tvEmptyDepartments.visibility = View.GONE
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
        fun newInstance(): DepartmentManagementFragment = DepartmentManagementFragment()
    }
}
