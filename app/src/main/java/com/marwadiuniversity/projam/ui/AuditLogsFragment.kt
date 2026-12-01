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
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.AuditLogItem
import kotlinx.coroutines.launch

class AuditLogsFragment : Fragment() {

    private val viewModel: AuditLogsViewModel by viewModels {
        AuditLogsViewModel.Factory(context = requireContext())
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var btnRefresh: ImageButton
    private lateinit var etSearchLogs: EditText
    private lateinit var chipGroupActions: ChipGroup
    private lateinit var rvAuditLogs: RecyclerView
    private lateinit var tvEmptyAuditLogs: TextView
    private lateinit var pbLoading: ProgressBar

    private lateinit var adapter: AuditLogsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_audit_logs, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupListeners()
        observeUiState()
    }

    private fun initViews(view: View) {
        toolbar = view.findViewById(R.id.toolbar_audit_logs)
        btnRefresh = view.findViewById(R.id.btn_refresh_audit_logs)
        etSearchLogs = view.findViewById(R.id.et_search_audit_logs)
        chipGroupActions = view.findViewById(R.id.chip_group_audit_actions)
        rvAuditLogs = view.findViewById(R.id.rv_audit_logs)
        tvEmptyAuditLogs = view.findViewById(R.id.tv_empty_audit_logs)
        pbLoading = view.findViewById(R.id.pb_audit_loading)

        adapter = AuditLogsAdapter { item ->
            showAuditLogDetailDialog(item)
        }
        rvAuditLogs.layoutManager = LinearLayoutManager(requireContext())
        rvAuditLogs.adapter = adapter
    }

    private fun setupListeners() {
        toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        btnRefresh.setOnClickListener {
            viewModel.refresh()
        }

        etSearchLogs.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.setSearchQuery(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        chipGroupActions.setOnCheckedStateChangeListener { _, checkedIds ->
            val action = when {
                checkedIds.contains(R.id.chip_audit_publish) -> "publish_results"
                checkedIds.contains(R.id.chip_audit_guide) -> "accept_guide_request"
                checkedIds.contains(R.id.chip_audit_capacity) -> "update_faculty_capacity"
                checkedIds.contains(R.id.chip_audit_deliverables) -> "create_deliverable"
                else -> "ALL"
            }
            viewModel.setActionFilter(action)
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is AuditLogsUiState.Loading -> {
                            pbLoading.visibility = View.VISIBLE
                        }
                        is AuditLogsUiState.Success -> {
                            pbLoading.visibility = if (state.isRefreshing) View.VISIBLE else View.GONE
                            adapter.submitList(state.filteredLogs)
                            tvEmptyAuditLogs.visibility = if (state.filteredLogs.isEmpty()) View.VISIBLE else View.GONE
                        }
                        is AuditLogsUiState.Error -> {
                            pbLoading.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun showAuditLogDetailDialog(item: AuditLogItem) {
        val dialog = BottomSheetDialog(requireContext())
        val dialogView = layoutInflater.inflate(R.layout.dialog_audit_log_details, null)
        dialog.setContentView(dialogView)

        val tvActionBadge: TextView = dialogView.findViewById(R.id.tv_modal_action_badge)
        val tvTimestamp: TextView = dialogView.findViewById(R.id.tv_modal_timestamp)
        val tvActor: TextView = dialogView.findViewById(R.id.tv_modal_actor)
        val tvTarget: TextView = dialogView.findViewById(R.id.tv_modal_target)
        val tvDetails: TextView = dialogView.findViewById(R.id.tv_modal_details)
        val btnClose: MaterialButton = dialogView.findViewById(R.id.btn_close_modal)

        tvActionBadge.text = item.actionBadgeText
        tvTimestamp.text = item.createdAt
        tvActor.text = "${item.actorName} (${item.actorRole}) [${item.actorId}]"
        val targetIdSnippet = if (!item.targetId.isNullOrBlank()) " • ${item.targetId}" else ""
        tvTarget.text = "${item.targetDisplayLabel}$targetIdSnippet"
        tvDetails.text = item.details

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    companion object {
        fun newInstance(): AuditLogsFragment {
            return AuditLogsFragment()
        }
    }
}
