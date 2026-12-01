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
import com.google.android.material.chip.ChipGroup
import com.marwadiuniversity.projam.R
import kotlinx.coroutines.launch

class UserDirectoryFragment : Fragment() {

    private val viewModel: UserDirectoryViewModel by viewModels {
        UserDirectoryViewModel.Factory(requireContext())
    }

    private lateinit var btnBack: ImageButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var progressLoading: ProgressBar
    private lateinit var etSearchUsers: EditText
    private lateinit var chipGroupRoles: ChipGroup
    private lateinit var rvUserDirectory: RecyclerView
    private lateinit var tvEmptyUsers: TextView

    private val adapter = UserDirectoryAdapter()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_user_directory, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        btnBack = view.findViewById(R.id.btn_back)
        btnRefresh = view.findViewById(R.id.btn_refresh_users)
        progressLoading = view.findViewById(R.id.progress_loading)
        etSearchUsers = view.findViewById(R.id.et_search_users)
        chipGroupRoles = view.findViewById(R.id.chip_group_roles)
        rvUserDirectory = view.findViewById(R.id.rv_user_directory)
        tvEmptyUsers = view.findViewById(R.id.tv_empty_users)

        rvUserDirectory.layoutManager = LinearLayoutManager(requireContext())
        rvUserDirectory.adapter = adapter
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnRefresh.setOnClickListener {
            viewModel.loadUsers()
        }

        etSearchUsers.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                viewModel.searchUsers(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        chipGroupRoles.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val selectedRole = when (checkedIds.first()) {
                R.id.chip_role_students -> "student"
                R.id.chip_role_faculty -> "faculty"
                R.id.chip_role_hod -> "hod"
                else -> "All"
            }
            viewModel.filterByRole(selectedRole)
        }

        adapter.onUserClick = { user ->
            showEditUserRoleDialog(user)
        }
    }

    private fun showEditUserRoleDialog(user: com.marwadiuniversity.projam.model.UserDirectoryItem) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_user_role, null)
        val tvUserInfo = dialogView.findViewById<TextView>(R.id.tv_dialog_user_info)
        val actvRole = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.actv_user_role)
        val actvDept = dialogView.findViewById<android.widget.AutoCompleteTextView>(R.id.actv_user_department)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_dialog_error)
        val btnCancel = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_dialog_cancel)
        val btnSave = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_dialog_save)

        tvUserInfo.text = "${user.name} • ${user.email}"

        val roles = arrayOf("Student", "Faculty", "HOD")
        val roleAdapter = android.widget.ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, roles)
        actvRole.setAdapter(roleAdapter)
        val currentRoleDisplay = when (user.role.lowercase()) {
            "faculty", "guide_faculty" -> "Faculty"
            "hod" -> "HOD"
            else -> "Student"
        }
        actvRole.setText(currentRoleDisplay, false)

        val deptAdapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            CompleteProfileFragment.STANDARD_DEPARTMENTS
        )
        actvDept.setAdapter(deptAdapter)
        actvDept.setText(user.department.ifBlank { "Civil Engineering" }, false)

        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val selectedRoleDisplay = actvRole.text?.toString().orEmpty().trim()
            val selectedDept = actvDept.text?.toString().orEmpty().trim()
            val cleanRole = when (selectedRoleDisplay.lowercase()) {
                "faculty" -> "faculty"
                "hod" -> "hod"
                else -> "student"
            }

            btnSave.isEnabled = false
            tvError.visibility = View.GONE

            viewModel.updateUserRoleAndDepartment(
                userId = user.id,
                role = cleanRole,
                department = selectedDept.ifBlank { "Civil Engineering" }
            ) { success, errorMsg ->
                btnSave.isEnabled = true
                if (success) {
                    dialog.dismiss()
                } else {
                    tvError.visibility = View.VISIBLE
                    tvError.text = errorMsg ?: "Failed to update user."
                }
            }
        }

        dialog.show()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressLoading.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    adapter.updateList(state.filteredUsers)

                    if (state.filteredUsers.isEmpty() && !state.isLoading) {
                        tvEmptyUsers.visibility = View.VISIBLE
                    } else {
                        tvEmptyUsers.visibility = View.GONE
                    }
                }
            }
        }
    }

    companion object {
        fun newInstance(): UserDirectoryFragment = UserDirectoryFragment()
    }
}
