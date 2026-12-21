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
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.LoginResult
import com.eventflow.app.ui.common.UiMessage
import com.eventflow.app.utils.ValidationUtils
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(private val authRepository: AuthRepository) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = false,
        @StringRes val emailError: Int? = null,
        @StringRes val passwordError: Int? = null,
    )

    sealed interface LoginEvent {
        data class OpenHome(val role: Role) : LoginEvent
        data class ShowMessage(val message: UiMessage) : LoginEvent
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _events = Channel<LoginEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun login(email: String, password: String, role: Role) {
        if (_uiState.value.isLoading) return // ignore double taps

        val emailError = when {
            email.isBlank() -> R.string.error_email_required
            !ValidationUtils.isValidEmail(email) -> R.string.error_email_invalid
            else -> null
        }
        val passwordError = when {
            password.isEmpty() -> R.string.error_password_required
            password.length < ValidationUtils.MIN_PASSWORD_LENGTH -> R.string.error_password_too_short
            else -> null
        }
        _uiState.value = UiState(emailError = emailError, passwordError = passwordError)
        if (emailError != null || passwordError != null) return

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val result = authRepository.login(email.trim(), password, role)
            _uiState.update { it.copy(isLoading = false) }
            val event = when (result) {
                is LoginResult.Success -> LoginEvent.OpenHome(result.user.role)
                is LoginResult.RoleMismatch -> LoginEvent.ShowMessage(
                    UiMessage(
                        if (result.registeredRole == Role.ORGANIZER) {
                            R.string.error_role_mismatch_organizer
                        } else {
                            R.string.error_role_mismatch_participant
                        }
                    )
                )
                LoginResult.AccountInactive -> LoginEvent.ShowMessage(UiMessage(R.string.error_account_inactive))
                LoginResult.InvalidCredentials -> LoginEvent.ShowMessage(UiMessage(R.string.error_invalid_credentials))
                LoginResult.ProfileMissing -> LoginEvent.ShowMessage(UiMessage(R.string.error_profile_missing))
                LoginResult.NetworkError -> LoginEvent.ShowMessage(UiMessage(R.string.error_network))
                LoginResult.Failed -> LoginEvent.ShowMessage(UiMessage(R.string.error_auth_failed))
            }
            _events.send(event)
        }
    }

    /** Skips the form when a sign-in survived from an earlier run (Firebase keeps it on the device). */
    private fun restoreSession() {
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val user = authRepository.restoreSession()
            _uiState.update { it.copy(isLoading = false) }
            if (user != null) _events.send(LoginEvent.OpenHome(user.role))
        }
    }

    init {
        restoreSession()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LoginViewModel(appContainer().authRepository) }
        }
    }
}
