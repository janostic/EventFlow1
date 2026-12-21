package com.eventflow.app.ui.auth

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.eventflow.app.R
import com.eventflow.app.data.model.Role
import com.eventflow.app.databinding.ActivityLoginBinding
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.appContainer
import com.eventflow.app.ui.common.collectWhenStarted
import com.eventflow.app.ui.common.text
import com.google.android.material.snackbar.Snackbar

/** Screen 1 — Sign in. Firebase Authentication in Firebase mode, mock accounts otherwise. */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: LoginViewModel by viewModels { LoginViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Already signed in (e.g. returning to the app): skip the form.
        appContainer.authRepository.currentUser.value?.let {
            openHome(it.role)
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // The sample-account hints only apply to the local prototype data.
        val localMode = !appContainer.usesFirebase
        binding.prototypeNotice.isVisible = localMode
        binding.demoAccountsText.isVisible = localMode

        binding.loginButton.setOnClickListener { submit() }
        binding.createAccountButton.setOnClickListener { startActivity(AppNavigator.register(this)) }
        binding.passwordInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }
        binding.emailInput.doAfterTextChanged { binding.emailLayout.error = null }
        binding.passwordInput.doAfterTextChanged { binding.passwordLayout.error = null }

        collectWhenStarted(viewModel.uiState, ::render)
        collectWhenStarted(viewModel.events) { event ->
            when (event) {
                is LoginViewModel.LoginEvent.OpenHome -> openHome(event.role)
                is LoginViewModel.LoginEvent.ShowMessage ->
                    Snackbar.make(binding.root, text(event.message), Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun submit() {
        val role = if (binding.roleToggle.checkedButtonId == R.id.organizerButton) Role.ORGANIZER else Role.PARTICIPANT
        viewModel.login(
            email = binding.emailInput.text?.toString().orEmpty(),
            password = binding.passwordInput.text?.toString().orEmpty(),
            role = role,
        )
    }

    private fun render(state: LoginViewModel.UiState) {
        binding.emailLayout.error = state.emailError?.let { getString(it) }
        binding.passwordLayout.error = state.passwordError?.let { getString(it) }
        binding.progress.isVisible = state.isLoading
        binding.loginButton.isEnabled = !state.isLoading
        binding.emailInput.isEnabled = !state.isLoading
        binding.passwordInput.isEnabled = !state.isLoading
        binding.roleToggle.isEnabled = !state.isLoading
        binding.createAccountButton.isEnabled = !state.isLoading
    }

    private fun openHome(role: Role) {
        startActivity(AppNavigator.home(this, role))
        finish()
    }
}
