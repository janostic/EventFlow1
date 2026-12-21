package com.eventflow.app.ui.auth

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.eventflow.app.R
import com.eventflow.app.data.model.Role
import com.eventflow.app.databinding.ActivityRegisterBinding
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.collectWhenStarted
import com.eventflow.app.ui.common.text
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/** Create an account: Firebase Authentication plus a `users/{uid}` profile in Firebase mode. */
class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private val viewModel: RegisterViewModel by viewModels { RegisterViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(R.string.title_register)

        binding.registerButton.setOnClickListener { submit() }
        binding.signInLink.setOnClickListener { finish() }
        binding.confirmPasswordInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }
        clearErrorOnEdit(binding.fullNameInput, binding.fullNameLayout)
        clearErrorOnEdit(binding.emailInput, binding.emailLayout)
        clearErrorOnEdit(binding.contactInput, binding.contactLayout)
        clearErrorOnEdit(binding.passwordInput, binding.passwordLayout)
        clearErrorOnEdit(binding.confirmPasswordInput, binding.confirmPasswordLayout)

        collectWhenStarted(viewModel.uiState, ::render)
        collectWhenStarted(viewModel.events) { event ->
            when (event) {
                is RegisterViewModel.RegisterEvent.Registered -> {
                    Toast.makeText(this, getString(R.string.msg_account_created, event.user.fullName), Toast.LENGTH_SHORT)
                        .show()
                    // Clear Login from the back stack so Back does not return to the sign-in form.
                    startActivity(
                        AppNavigator.home(this, event.user.role)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                    finish()
                }
                is RegisterViewModel.RegisterEvent.ShowMessage ->
                    Snackbar.make(binding.root, text(event.message), Snackbar.LENGTH_LONG).show()
            }
        }
    }

    /** Back to the existing sign-in screen instead of starting a new one. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun clearErrorOnEdit(input: TextInputEditText, layout: TextInputLayout) {
        input.doAfterTextChanged { layout.error = null }
    }

    private fun submit() {
        viewModel.register(
            RegisterViewModel.Form(
                fullName = binding.fullNameInput.text?.toString().orEmpty(),
                email = binding.emailInput.text?.toString().orEmpty(),
                contactNumber = binding.contactInput.text?.toString().orEmpty(),
                password = binding.passwordInput.text?.toString().orEmpty(),
                confirmPassword = binding.confirmPasswordInput.text?.toString().orEmpty(),
                role = if (binding.roleToggle.checkedButtonId == R.id.organizerButton) Role.ORGANIZER else Role.PARTICIPANT,
            )
        )
    }

    private fun render(state: RegisterViewModel.UiState) {
        binding.fullNameLayout.error = state.fullNameError?.let { getString(it) }
        binding.emailLayout.error = state.emailError?.let { getString(it) }
        binding.contactLayout.error = state.contactError?.let { getString(it) }
        binding.passwordLayout.error = state.passwordError?.let { getString(it) }
        binding.confirmPasswordLayout.error = state.confirmError?.let { getString(it) }

        val enabled = !state.isLoading
        binding.progress.isVisible = state.isLoading
        binding.registerButton.isEnabled = enabled
        binding.signInLink.isEnabled = enabled
        binding.roleToggle.isEnabled = enabled
        listOf(
            binding.fullNameInput, binding.emailInput, binding.contactInput,
            binding.passwordInput, binding.confirmPasswordInput,
        ).forEach { it.isEnabled = enabled }
    }
}
