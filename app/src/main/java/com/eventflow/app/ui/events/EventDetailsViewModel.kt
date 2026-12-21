package com.eventflow.app.ui.events

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.eventflow.app.R
import com.eventflow.app.appContainer
import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.EventRepository
import com.eventflow.app.data.repository.RegistrationRepository
import com.eventflow.app.domain.registration.CancellationResult
import com.eventflow.app.domain.registration.RegistrationEngine
import com.eventflow.app.domain.registration.RegistrationError
import com.eventflow.app.domain.registration.RegistrationResult
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.UiMessage
import com.eventflow.app.ui.common.messageRes
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

enum class DetailAction { REGISTER, JOIN_WAITLIST, CANCEL_REGISTRATION, LEAVE_WAITLIST }

class EventDetailsViewModel(
    savedStateHandle: SavedStateHandle,
    eventRepository: EventRepository,
    private val registrationRepository: RegistrationRepository,
    authRepository: AuthRepository,
    private val clock: () -> Instant,
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = true,
        val notFound: Boolean = false,
        val event: Event? = null,
        /** The participant's current (non-cancelled) registration, if any. */
        val myRegistration: Registration? = null,
        val primaryAction: DetailAction? = null,
        val primaryEnabled: Boolean = false,
        val secondaryAction: DetailAction? = null,
        val secondaryEnabled: Boolean = false,
        /** Why the action is unavailable, e.g. "The registration deadline has passed." */
        @StringRes val blockedReason: Int? = null,
        val isSubmitting: Boolean = false,
    )

    sealed interface DetailEvent {
        data class ShowMessage(val message: UiMessage) : DetailEvent
        data object OfferWaitlist : DetailEvent
    }

    private val eventId: String =
        checkNotNull(savedStateHandle.get<String>(AppNavigator.EXTRA_EVENT_ID)) { "Missing event id" }
    private val user: User = requireNotNull(authRepository.currentUser.value) { "No signed-in user" }
    private val submitting = MutableStateFlow(false)

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    // Only the participant's own records: in Firebase mode nobody else's are readable.
    val uiState: StateFlow<UiState> = combine(
        eventRepository.observeEvent(eventId),
        registrationRepository.observeUserRegistrations(user.uid)
            .map { mine -> mine.filter { it.eventId == eventId } },
        submitting,
    ) { event, registrations, busy ->
        if (event == null) UiState(isLoading = false, notFound = true) else buildState(event, registrations, busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun onPrimaryAction() {
        when (uiState.value.primaryAction) {
            DetailAction.REGISTER -> register()
            DetailAction.JOIN_WAITLIST -> joinWaitlist()
            else -> Unit
        }
    }

    fun register() = submit {
        when (val result = registrationRepository.register(eventId, user)) {
            is RegistrationResult.Success -> showMessage(R.string.msg_registered)
            is RegistrationResult.Failure ->
                if (result.error == RegistrationError.EVENT_FULL) {
                    // The last seat was taken a moment ago: offer the waitlist instead.
                    _events.send(DetailEvent.OfferWaitlist)
                } else {
                    showMessage(result.error.messageRes())
                }
        }
    }

    fun joinWaitlist() = submit {
        when (val result = registrationRepository.joinWaitlist(eventId, user)) {
            is RegistrationResult.Success -> showMessage(R.string.msg_waitlisted)
            is RegistrationResult.Failure -> showMessage(result.error.messageRes())
        }
    }

    fun cancelMyRegistration() {
        val registration = uiState.value.myRegistration ?: return
        submit {
            when (val result = registrationRepository.cancel(eventId, registration.registrationId, user)) {
                is CancellationResult.Success -> showMessage(
                    if (registration.status == RegistrationStatus.WAITLISTED) R.string.msg_left_waitlist
                    else R.string.msg_cancelled
                )
                is CancellationResult.Failure -> showMessage(result.error.messageRes())
            }
        }
    }

    private fun buildState(event: Event, registrations: List<Registration>, busy: Boolean): UiState {
        val now = clock()
        val mine = registrations.lastOrNull { it.userId == user.uid && it.status != RegistrationStatus.CANCELLED }
        val base = UiState(isLoading = false, event = event, myRegistration = mine, isSubmitting = busy)

        if (mine == null) {
            val error = RegistrationEngine.checkEligibility(event, user, registrations, now)
            return if (error != null) {
                base.copy(primaryAction = DetailAction.REGISTER, primaryEnabled = false, blockedReason = error.messageRes())
            } else {
                base.copy(
                    // While people are waitlisted, free seats are for the organizer to approve.
                    primaryAction = if (event.acceptsDirectRegistration) DetailAction.REGISTER else DetailAction.JOIN_WAITLIST,
                    primaryEnabled = !busy,
                )
            }
        }

        return when (mine.status) {
            RegistrationStatus.REGISTERED -> {
                val canCancel = now.isBefore(event.cancellationCutoff)
                base.copy(
                    secondaryAction = DetailAction.CANCEL_REGISTRATION,
                    secondaryEnabled = canCancel && !busy,
                    blockedReason = if (canCancel) null else R.string.error_cutoff_passed,
                )
            }
            RegistrationStatus.WAITLISTED -> base.copy(
                secondaryAction = DetailAction.LEAVE_WAITLIST,
                secondaryEnabled = !busy,
            )
            // Declined by the organizer: no action is offered (the reason is shown on the card).
            // Attended: nothing left to do. Cancelled is excluded when choosing `mine`.
            RegistrationStatus.DECLINED, RegistrationStatus.ATTENDED, RegistrationStatus.CANCELLED -> base
        }
    }

    /** Runs one request at a time; extra taps while it runs are ignored. */
    private fun submit(block: suspend () -> Unit) {
        if (submitting.value) return
        submitting.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                submitting.value = false
            }
        }
    }

    private suspend fun showMessage(@StringRes resId: Int) {
        _events.send(DetailEvent.ShowMessage(UiMessage(resId)))
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = appContainer()
                EventDetailsViewModel(
                    createSavedStateHandle(),
                    c.eventRepository,
                    c.registrationRepository,
                    c.authRepository,
                    c.clock,
                )
            }
        }
    }
}
