package com.eventflow.app.ui.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.eventflow.app.R
import com.eventflow.app.appContainer
import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.RegisterResult
import com.eventflow.app.ui.common.UiMessage
import com.eventflow.app.utils.ValidationUtils
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RegisterViewModel(private val authRepository: AuthRepository) : ViewModel() {

    data class Form(
        val fullName: String,
        val email: String,
        val contactNumber: String,
        val password: String,
        val confirmPassword: String,
        val role: Role,
    )

    data class UiState(
        val isLoading: Boolean = false,
        @StringRes val fullNameError: Int? = null,
        @StringRes val emailError: Int? = null,
        @StringRes val contactError: Int? = null,
        @StringRes val passwordError: Int? = null,
        @StringRes val confirmError: Int? = null,
    )

    sealed interface RegisterEvent {
        data class Registered(val user: User) : RegisterEvent
        data class ShowMessage(val message: UiMessage) : RegisterEvent
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _events = Channel<RegisterEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun register(form: Form) {
        if (_uiState.value.isLoading) return // ignore double taps

        val errors = validate(form)
        _uiState.value = errors
        if (errors.hasErrors()) return

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val result = authRepository.register(
                fullName = form.fullName.trim(),
                email = form.email.trim(),
                password = form.password,
                contactNumber = form.contactNumber.trim(),
                role = form.role,
            )
            _uiState.update { it.copy(isLoading = false) }
            when (result) {
                is RegisterResult.Success -> _events.send(RegisterEvent.Registered(result.user))
                RegisterResult.EmailInUse -> _uiState.update { it.copy(emailError = R.string.error_email_in_use) }
                RegisterResult.InvalidEmail -> _uiState.update { it.copy(emailError = R.string.error_email_invalid) }
                RegisterResult.WeakPassword -> _uiState.update { it.copy(passwordError = R.string.error_weak_password) }
                RegisterResult.ProfileRejected -> message(R.string.error_profile_rejected)
                RegisterResult.NetworkError -> message(R.string.error_network)
                RegisterResult.Failed -> message(R.string.error_register_failed)
            }
        }
    }

    private suspend fun message(@StringRes resId: Int) {
        _events.send(RegisterEvent.ShowMessage(UiMessage(resId)))
    }

    private fun validate(form: Form) = UiState(
        fullNameError = when {
            form.fullName.isBlank() -> R.string.error_full_name_required
            form.fullName.trim().length > ValidationUtils.MAX_NAME_LENGTH -> R.string.error_too_long
            else -> null
        },
        emailError = when {
            form.email.isBlank() -> R.string.error_email_required
            !ValidationUtils.isValidEmail(form.email) -> R.string.error_email_invalid
            else -> null
        },
        contactError = if (ValidationUtils.isValidContactNumber(form.contactNumber)) null else R.string.error_contact_invalid,
        passwordError = when {
            form.password.isEmpty() -> R.string.error_password_required
            form.password.length < ValidationUtils.MIN_PASSWORD_LENGTH -> R.string.error_password_too_short
            else -> null
        },
        confirmError = if (form.confirmPassword != form.password) R.string.error_password_mismatch else null,
    )

    private fun UiState.hasErrors() =
        listOf(fullNameError, emailError, contactError, passwordError, confirmError).any { it != null }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { RegisterViewModel(appContainer().authRepository) }
        }
    }
}
