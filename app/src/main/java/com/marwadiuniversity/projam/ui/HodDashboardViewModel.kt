package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.HodRepository
import com.marwadiuniversity.projam.data.HodRepositoryImpl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HodDashboardViewModel(
    private val authRepository: AuthRepository,
    private val hodRepository: HodRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HodDashboardUiState(isLoading = true))
    val uiState: StateFlow<HodDashboardUiState> = _uiState.asStateFlow()

    init {
        loadDashboard()
        observeRealtime()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            hodRepository.observeHodRealtime().collectLatest {
                loadDashboard(silent = true)
            }
        }
    }

    fun loadDashboard(silent: Boolean = false) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }
        val profile = authRepository.getCurrentUserProfile()

        viewModelScope.launch {
            val result = hodRepository.getHodDashboardOverview()
            result.onSuccess { overview ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    hodProfile = profile,
                    overview = overview,
                    errorMessage = null
                )
            }.onFailure { ex ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    hodProfile = profile,
                    errorMessage = ex.localizedMessage ?: "Failed to load HOD dashboard."
                )
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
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
            val hodRepo = HodRepositoryImpl.getInstance(context)
            return HodDashboardViewModel(authRepo, hodRepo) as T
        }
    }
}
