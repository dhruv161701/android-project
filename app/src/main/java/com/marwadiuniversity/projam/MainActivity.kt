package com.marwadiuniversity.projam

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.marwadiuniversity.projam.databinding.ActivityMainBinding
import com.marwadiuniversity.projam.ui.AssignedProjectsFragment
import com.marwadiuniversity.projam.ui.AuthUiState
import com.marwadiuniversity.projam.ui.AuthViewModel
import com.marwadiuniversity.projam.ui.CompleteProfileFragment
import com.marwadiuniversity.projam.ui.CreateTeamFragment
import com.marwadiuniversity.projam.ui.FacultyDashboardFragment
import com.marwadiuniversity.projam.ui.FacultyRequestsInboxFragment
import com.marwadiuniversity.projam.ui.MeetingRecordsFragment
import com.marwadiuniversity.projam.ui.MyTeamFragment
import com.marwadiuniversity.projam.ui.ProjectMonitoringFragment
import com.marwadiuniversity.projam.ui.HodDashboardFragment
import com.marwadiuniversity.projam.ui.DepartmentManagementFragment
import com.marwadiuniversity.projam.ui.AcademicPeriodFragment
import com.marwadiuniversity.projam.ui.FacultyDirectoryFragment
import com.marwadiuniversity.projam.ui.UserDirectoryFragment
import com.marwadiuniversity.projam.ui.ReviewManagementFragment
import com.marwadiuniversity.projam.ui.ReviewDetailsFragment
import com.marwadiuniversity.projam.ui.ReviewerDashboardFragment
import com.marwadiuniversity.projam.ui.ReviewSessionDetailsFragment
import com.marwadiuniversity.projam.ui.StudentEvaluationFragment
import com.marwadiuniversity.projam.ui.ReviewSummaryFragment
import com.marwadiuniversity.projam.ui.RolePlaceholderFragment
import com.marwadiuniversity.projam.ui.RoleSelectionFragment
import com.marwadiuniversity.projam.ui.StudentDashboardFragment
import com.marwadiuniversity.projam.ui.WelcomeFragment
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: AuthViewModel by viewModels {
        AuthViewModel.Factory(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        currentAuthenticatedUserId = savedInstanceState?.getString("KEY_CURRENT_AUTH_USER_ID")

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Handle cold-start deep link
        handleIncomingDeepLink(intent)

        // Observe UI state and navigate
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    navigateForState(state)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("KEY_CURRENT_AUTH_USER_ID", currentAuthenticatedUserId)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed()
    }

    private fun handleIncomingDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if ((data.scheme == "projam") && (data.host == "auth-callback")) {
            val callbackIntent = Intent(intent)
            intent.data = null
            setIntent(Intent(this, MainActivity::class.java))
            viewModel.handleAuthCallback(callbackIntent)
        } else if ((data.scheme == "projam") && (data.host == "github-callback")) {
            val code = data.getQueryParameter("code")
            intent.data = null
            setIntent(Intent(this, MainActivity::class.java))
            if (!code.isNullOrBlank()) {
                lifecycleScope.launch {
                    val prefs = com.marwadiuniversity.projam.data.DevRolePreferences.getInstance(this@MainActivity)
                    val result = com.marwadiuniversity.projam.data.GithubOAuthHelper.exchangeCodeForToken(code, prefs)
                    if (result.isSuccess) {
                        android.widget.Toast.makeText(this@MainActivity, "GitHub Account Connected!", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        android.widget.Toast.makeText(this@MainActivity, "GitHub Auth Failed: ${result.exceptionOrNull()?.message}", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private var currentAuthenticatedUserId: String? = null

    private fun navigateForState(state: AuthUiState) {
        val currentFragment = supportFragmentManager.findFragmentById(R.id.fragment_container)

        val targetFragment: Fragment? = when (state) {
            AuthUiState.Initializing,
            is AuthUiState.Unauthenticated -> {
                currentAuthenticatedUserId = null
                intent?.data = null
                setIntent(Intent(this, MainActivity::class.java))
                supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                if (currentFragment !is WelcomeFragment) WelcomeFragment.newInstance() else null
            }
            is AuthUiState.RoleSelection -> {
                val newUserId = state.user.id
                val userChanged = (currentAuthenticatedUserId != null && currentAuthenticatedUserId != newUserId)
                currentAuthenticatedUserId = newUserId
                if (userChanged || currentFragment !is RoleSelectionFragment) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    RoleSelectionFragment.newInstance()
                } else null
            }
            is AuthUiState.ProfileConfirmation -> {
                val newUserId = state.user.id
                val userChanged = (currentAuthenticatedUserId != null && currentAuthenticatedUserId != newUserId)
                currentAuthenticatedUserId = newUserId
                if (userChanged || currentFragment !is CompleteProfileFragment) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    CompleteProfileFragment.newInstance()
                } else null
            }
            is AuthUiState.AuthenticatedPlaceholder -> {
                supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                if (currentFragment !is RolePlaceholderFragment) RolePlaceholderFragment.newInstance() else null
            }
            is AuthUiState.StudentPanel -> {
                val newUserId = state.user.id
                val userChanged = (currentAuthenticatedUserId != null && currentAuthenticatedUserId != newUserId)
                currentAuthenticatedUserId = newUserId
                if (userChanged) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    StudentDashboardFragment.newInstance()
                } else if (currentFragment == null && supportFragmentManager.backStackEntryCount == 0) {
                    StudentDashboardFragment.newInstance()
                } else if (currentFragment is WelcomeFragment || currentFragment is RoleSelectionFragment || currentFragment is CompleteProfileFragment || currentFragment is RolePlaceholderFragment) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    StudentDashboardFragment.newInstance()
                } else {
                    null
                }
            }
            is AuthUiState.FacultyPanel -> {
                val newUserId = state.user.id
                val userChanged = (currentAuthenticatedUserId != null && currentAuthenticatedUserId != newUserId)
                currentAuthenticatedUserId = newUserId
                if (userChanged) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    FacultyDashboardFragment.newInstance()
                } else if (currentFragment == null && supportFragmentManager.backStackEntryCount == 0) {
                    FacultyDashboardFragment.newInstance()
                } else if (currentFragment is WelcomeFragment || currentFragment is RoleSelectionFragment || currentFragment is CompleteProfileFragment || currentFragment is RolePlaceholderFragment) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    FacultyDashboardFragment.newInstance()
                } else {
                    null
                }
            }
            is AuthUiState.HodPanel -> {
                val newUserId = state.user.id
                val userChanged = (currentAuthenticatedUserId != null && currentAuthenticatedUserId != newUserId)
                currentAuthenticatedUserId = newUserId
                if (userChanged) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    HodDashboardFragment.newInstance()
                } else if (currentFragment == null && supportFragmentManager.backStackEntryCount == 0) {
                    HodDashboardFragment.newInstance()
                } else if (currentFragment is WelcomeFragment || currentFragment is RoleSelectionFragment || currentFragment is CompleteProfileFragment || currentFragment is RolePlaceholderFragment) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    HodDashboardFragment.newInstance()
                } else {
                    null
                }
            }
            is AuthUiState.ReviewPanelFaculty -> {
                val newUserId = state.user.id
                val userChanged = (currentAuthenticatedUserId != null && currentAuthenticatedUserId != newUserId)
                currentAuthenticatedUserId = newUserId
                if (userChanged) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    FacultyDashboardFragment.newInstance()
                } else if (currentFragment == null && supportFragmentManager.backStackEntryCount == 0) {
                    FacultyDashboardFragment.newInstance()
                } else if (currentFragment is WelcomeFragment || currentFragment is RoleSelectionFragment || currentFragment is CompleteProfileFragment || currentFragment is RolePlaceholderFragment) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    FacultyDashboardFragment.newInstance()
                } else {
                    null
                }
            }
        }

        targetFragment?.let { fragment ->
            supportFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.fragment_container, fragment)
                .commitAllowingStateLoss()
        }
    }
}
