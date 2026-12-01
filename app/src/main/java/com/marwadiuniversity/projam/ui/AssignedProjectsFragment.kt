package com.marwadiuniversity.projam.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.FragmentAssignedProjectsBinding
import com.marwadiuniversity.projam.model.AssignedProject
import kotlinx.coroutines.launch

class AssignedProjectsFragment : Fragment() {

    private var _binding: FragmentAssignedProjectsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: FacultyDashboardViewModel by activityViewModels {
        FacultyDashboardViewModel.Factory(requireContext())
    }

    private lateinit var adapter: AssignedProjectsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAssignedProjectsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBackAssignedProjects.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        setupRecyclerView()
        setupSearchAndFilters()
        observeViewModel()
        viewModel.loadDashboard(silent = true)
    }

    private fun setupRecyclerView() {
        adapter = AssignedProjectsAdapter { project ->
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(
                    R.id.fragment_container,
                    ProjectMonitoringFragment.newInstance(project.projectId)
                )
                .addToBackStack(null)
                .commit()
        }

        binding.rvAssignedProjectsList.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@AssignedProjectsFragment.adapter
        }
    }

    private fun setupSearchAndFilters() {
        binding.etSearchAssignedProjects.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                viewModel.searchAssignedProjects(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.chipGroupProjectFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val selectedStatus = when (checkedIds.firstOrNull()) {
                R.id.chip_filter_in_progress -> "In Progress"
                R.id.chip_filter_completed -> "Completed"
                R.id.chip_filter_proposed -> "Proposed"
                else -> "All"
            }
            viewModel.filterByStatus(selectedStatus)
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

    private fun renderState(state: FacultyDashboardUiState) {
        binding.progressAssignedProjectsList.isVisible = state.isLoading

        val list = state.filteredProjects
        adapter.submitList(list)

        val isEmpty = list.isEmpty() && !state.isLoading
        binding.layoutNoAssignedProjectsFound.isVisible = isEmpty
        binding.rvAssignedProjectsList.isVisible = !isEmpty

        binding.tvAssignedProjectsSubtitle.text = "${list.size} ${if (list.size == 1) "team" else "teams"} under your active guidance"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance() = AssignedProjectsFragment()
    }
}
