package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.GuideRepository
import com.marwadiuniversity.projam.data.GuideRepositoryImpl
import com.marwadiuniversity.projam.model.GuideRequest
import com.marwadiuniversity.projam.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FacultyViewModel(
    private val authRepository: AuthRepository,
    private val guideRepository: GuideRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FacultyRequestsUiState(isLoading = true))
    val uiState: StateFlow<FacultyRequestsUiState> = _uiState.asStateFlow()

    init {
        loadRequests()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            guideRepository.observeGuideRealtime().collectLatest {
                loadRequests()
            }
        }
    }

    fun getCurrentFacultyProfile(): UserProfile? {
        return authRepository.getCurrentUserProfile()
    }

    fun loadRequests() {
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

        viewModelScope.launch {
            val result = guideRepository.getFacultyGuideRequests()
            result.onSuccess { requests ->
                val pending = requests.filter { it.isPending }
                val accepted = requests.filter { it.isAccepted }
                val rejected = requests.filter { it.isRejected || it.isCancelled }

                val displayed = when (_uiState.value.selectedTab) {
                    GuideRequestTab.PENDING -> pending
                    GuideRequestTab.ACCEPTED -> accepted
                    GuideRequestTab.REJECTED -> rejected
                }

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    allRequests = requests,
                    displayedRequests = displayed,
                    pendingCount = pending.size,
                    acceptedCount = accepted.size,
                    rejectedCount = rejected.size
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = ex.localizedMessage ?: "Failed to load guide requests."
                )
            }
        }
    }

    fun selectTab(tab: GuideRequestTab) {
        val requests = _uiState.value.allRequests
        val displayed = when (tab) {
            GuideRequestTab.PENDING -> requests.filter { it.isPending }
            GuideRequestTab.ACCEPTED -> requests.filter { it.isAccepted }
            GuideRequestTab.REJECTED -> requests.filter { it.isRejected || it.isCancelled }
        }
        _uiState.value = _uiState.value.copy(selectedTab = tab, displayedRequests = displayed)
    }

    fun acceptRequest(request: GuideRequest) {
        if (!request.isPending) {
            _uiState.value = _uiState.value.copy(errorMessage = "This request is no longer pending.")
            return
        }

        _uiState.value = _uiState.value.copy(isProcessingAction = true, errorMessage = null, actionSuccessMessage = null)

        viewModelScope.launch {
            val result = guideRepository.respondToGuideRequest(
                requestId = request.id,
                action = "accept",
                remarks = null
            )
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isProcessingAction = false,
                    actionSuccessMessage = "Accepted guide request for ${request.teamName}! Assigned as project guide.",
                    selectedRequestForDetails = null
                )
                loadRequests()
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isProcessingAction = false,
                    errorMessage = ex.localizedMessage ?: "Failed to accept request."
                )
            }
        }
    }

    fun rejectRequest(request: GuideRequest, remarks: String? = null) {
        if (!request.isPending) {
            _uiState.value = _uiState.value.copy(errorMessage = "This request is no longer pending.")
            return
        }

        _uiState.value = _uiState.value.copy(isProcessingAction = true, errorMessage = null, actionSuccessMessage = null)

        viewModelScope.launch {
            val result = guideRepository.respondToGuideRequest(
                requestId = request.id,
                action = "reject",
                remarks = remarks
            )
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isProcessingAction = false,
                    actionSuccessMessage = "Guide request rejected.",
                    selectedRequestForDetails = null
                )
                loadRequests()
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isProcessingAction = false,
                    errorMessage = ex.localizedMessage ?: "Failed to reject request."
                )
            }
        }
    }

    fun selectRequestForDetails(request: GuideRequest?) {
        _uiState.value = _uiState.value.copy(selectedRequestForDetails = request)
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(actionSuccessMessage = null, errorMessage = null)
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.signOut()
            onSignedOut()
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val prefs = DevRolePreferences.getInstance(context)
            val authRepo = AuthRepositoryImpl(devRolePreferences = prefs)
            val guideRepo = GuideRepositoryImpl(devRolePreferences = prefs)
            return FacultyViewModel(authRepo, guideRepo) as T
        }
    }
}
