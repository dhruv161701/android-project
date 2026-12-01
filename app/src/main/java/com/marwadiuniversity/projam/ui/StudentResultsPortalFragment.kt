package com.marwadiuniversity.projam.ui

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentStudentResultsPortalBinding
import com.marwadiuniversity.projam.model.StudentPublishedResultDetail
import kotlinx.coroutines.launch

class StudentResultsPortalFragment : Fragment() {

    private var _binding: FragmentStudentResultsPortalBinding? = null
    private val binding get() = _binding!!

    private val authViewModel: AuthViewModel by activityViewModels {
        AuthViewModel.Factory(requireContext())
    }

    private val viewModel: StudentResultsPortalViewModel by viewModels {
        val studentId = (authViewModel.uiState.value as? AuthUiState.StudentPanel)?.user?.id
        StudentResultsPortalViewModel.Factory(requireContext(), studentId)
    }

    private lateinit var adapter: StudentPublishedResultsAdapter
    private var detailDialog: Dialog? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStudentResultsPortalBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerView()
        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }
        binding.btnToolbarRefresh.setOnClickListener {
            viewModel.loadPublishedResults()
        }
    }

    private fun setupRecyclerView() {
        adapter = StudentPublishedResultsAdapter { item ->
            viewModel.loadResultDetail(item.resultId)
        }
        binding.rvPublishedResults.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@StudentResultsPortalFragment.adapter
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

    private fun renderState(state: StudentResultsPortalUiState) {
        when (state) {
            is StudentResultsPortalUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.layoutEmptyState.visibility = View.GONE
                binding.tvErrorBanner.visibility = View.GONE
                binding.rvPublishedResults.visibility = View.GONE
            }
            is StudentResultsPortalUiState.Success -> {
                binding.progressBar.visibility = if (state.isRefreshing || state.isLoadingDetail) View.VISIBLE else View.GONE
                binding.layoutEmptyState.visibility = View.GONE
                binding.tvErrorBanner.visibility = View.GONE
                binding.rvPublishedResults.visibility = View.VISIBLE

                adapter.submitList(state.results)

                if (state.selectedDetail != null) {
                    showDetailDialog(state.selectedDetail)
                } else {
                    detailDialog?.dismiss()
                    detailDialog = null
                }
            }
            is StudentResultsPortalUiState.Empty -> {
                binding.progressBar.visibility = View.GONE
                binding.layoutEmptyState.visibility = View.VISIBLE
                binding.tvEmptySubtitle.text = state.message
                binding.tvErrorBanner.visibility = View.GONE
                binding.rvPublishedResults.visibility = View.GONE
            }
            is StudentResultsPortalUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                binding.layoutEmptyState.visibility = View.GONE
                binding.tvErrorBanner.text = state.message
                binding.tvErrorBanner.visibility = View.VISIBLE
                binding.rvPublishedResults.visibility = View.GONE
            }
        }
    }

    private fun showDetailDialog(detail: StudentPublishedResultDetail) {
        if (detailDialog?.isShowing == true) return

        val dialog = Dialog(requireContext(), android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_student_published_result_detail, null)
        dialog.setContentView(dialogView)

        val tvReviewName: TextView = dialogView.findViewById(R.id.tv_dialog_review_name)
        val tvMeta: TextView = dialogView.findViewById(R.id.tv_dialog_published_meta)
        val tvFinalScore: TextView = dialogView.findViewById(R.id.tv_dialog_final_score)
        val tvPercentage: TextView = dialogView.findViewById(R.id.tv_dialog_percentage)
        val btnClose: ImageButton = dialogView.findViewById(R.id.btn_dialog_close)
        val btnDismiss: MaterialButton = dialogView.findViewById(R.id.btn_dialog_dismiss)
        val containerCriteria: LinearLayout = dialogView.findViewById(R.id.container_published_criteria)

        tvReviewName.text = detail.reviewName
        val period = detail.academicPeriodName ?: "Academic Period"
        val date = detail.publishedAt ?: "Recently"
        val studentPrefix = if (!detail.studentName.isNullOrBlank()) "${detail.studentName} • " else ""
        tvMeta.text = "$studentPrefix$period • Published: $date"

        tvFinalScore.text = String.format("%.1f / %.0f", detail.totalObtainedMarks, detail.maxPossibleMarks)
        tvPercentage.text = String.format("%.1f%%", detail.percentage)

        // Populate criteria list
        containerCriteria.removeAllViews()
        detail.criterionBreakdown.forEach { crit ->
            val row = LayoutInflater.from(requireContext())
                .inflate(android.R.layout.simple_list_item_2, containerCriteria, false)
            val text1: TextView = row.findViewById(android.R.id.text1)
            val text2: TextView = row.findViewById(android.R.id.text2)
            text1.text = "${crit.criterionName}: ${crit.obtainedMarks} / ${crit.maxMarks}"
            text1.textSize = 14f
            text2.text = crit.description ?: "Verified average score across panel reviewers"
            text2.textSize = 11f
            containerCriteria.addView(row)
        }

        val dismissAction = View.OnClickListener {
            dialog.dismiss()
            viewModel.dismissDetailDialog()
        }
        btnClose.setOnClickListener(dismissAction)
        btnDismiss.setOnClickListener(dismissAction)
        dialog.setOnDismissListener {
            viewModel.dismissDetailDialog()
        }

        detailDialog = dialog
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        detailDialog?.dismiss()
        detailDialog = null
        _binding = null
    }

    companion object {
        fun newInstance(): StudentResultsPortalFragment = StudentResultsPortalFragment()
    }
}
