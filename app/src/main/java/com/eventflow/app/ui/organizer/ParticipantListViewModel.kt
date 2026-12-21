package com.eventflow.app.ui.organizer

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
import com.eventflow.app.domain.registration.RegistrationResult
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.UiMessage
import com.eventflow.app.ui.common.messageRes
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class StatusFilter(val status: RegistrationStatus?) {
    ALL(null),
    REGISTERED(RegistrationStatus.REGISTERED),
    WAITLISTED(RegistrationStatus.WAITLISTED),
    DECLINED(RegistrationStatus.DECLINED),
    CANCELLED(RegistrationStatus.CANCELLED),
    ATTENDED(RegistrationStatus.ATTENDED),
}

data class ParticipantItem(
    val registration: Registration,
    val waitlistPosition: Int?,
    /** True when a seat is free, so this waitlisted person can be approved. */
    val canApprove: Boolean = false,
    /** True while an approve/decline request is running; the buttons are disabled. */
    val isBusy: Boolean = false,
)

class ParticipantListViewModel(
    savedStateHandle: SavedStateHandle,
    eventRepository: EventRepository,
    private val registrationRepository: RegistrationRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = true,
        @StringRes val error: Int? = null,
        val eventTitle: String = "",
        val items: List<ParticipantItem> = emptyList(),
        val counts: Map<RegistrationStatus, Int> = emptyMap(),
        val total: Int = 0,
        val capacity: Int = 0,
        val seatsTaken: Int = 0,
        val freeSeats: Int = 0,
        val waitlisted: Int = 0,
        val isFiltered: Boolean = false,
    )

    sealed interface ListEvent {
        data class ShowMessage(val message: UiMessage) : ListEvent
    }

    private val eventId: String =
        checkNotNull(savedStateHandle.get<String>(AppNavigator.EXTRA_EVENT_ID)) { "Missing event id" }
    private val user: User = requireNotNull(authRepository.currentUser.value) { "No signed-in user" }
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(StatusFilter.ALL)
    private val busy = MutableStateFlow(false)

    private val _events = Channel<ListEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<UiState> = combine(
        eventRepository.observeEvent(eventId),
        registrationRepository.observeEventRegistrations(eventId),
        query,
        filter,
        busy,
    ) { event, registrations, q, f, isBusy -> buildState(event, registrations, q, f, isBusy) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun onQueryChanged(value: String) {
        query.value = value
    }

    fun onFilterChanged(value: StatusFilter) {
        filter.value = value
    }

    fun approve(item: ParticipantItem) = decide(item, R.string.msg_approved) { id ->
        registrationRepository.approve(eventId, id, user)
    }

    fun decline(item: ParticipantItem) = decide(item, R.string.msg_declined) { id ->
        registrationRepository.decline(eventId, id, user)
    }

    /** Runs one decision at a time; taps while one is running are ignored. */
    private fun decide(
        item: ParticipantItem,
        @StringRes successMessage: Int,
        request: suspend (registrationId: String) -> RegistrationResult,
    ) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                val message = when (val result = request(item.registration.registrationId)) {
                    is RegistrationResult.Success ->
                        UiMessage(successMessage, listOf(item.registration.participantName))
                    is RegistrationResult.Failure -> UiMessage(result.error.messageRes())
                }
                _events.send(ListEvent.ShowMessage(message))
            } finally {
                busy.value = false
            }
        }
    }

    private fun buildState(
        event: Event?,
        registrations: List<Registration>,
        query: String,
        filter: StatusFilter,
        isBusy: Boolean,
    ): UiState {
        if (event == null) return UiState(isLoading = false, error = R.string.error_event_not_found)
        // Ownership check (BR-03): organizers see participants of their own events only.
        if (event.organizerId != user.uid) return UiState(isLoading = false, error = R.string.error_not_event_owner)

        val waitlistPositions = registrations
            .filter { it.status == RegistrationStatus.WAITLISTED }
            .sortedBy { it.queueSequence ?: Long.MAX_VALUE }
            .mapIndexed { index, registration -> registration.registrationId to index + 1 }
            .toMap()

        val q = query.trim()
        val items = registrations.asSequence()
            .filter { filter.status == null || it.status == filter.status }
            .filter { q.isEmpty() || it.participantName.contains(q, ignoreCase = true) }
            .sortedWith(
                compareBy<Registration>(
                    { statusOrder(it.status) },
                    { it.queueSequence ?: 0L },
                    { it.participantName },
                )
            )
            .map {
                ParticipantItem(
                    registration = it,
                    waitlistPosition = waitlistPositions[it.registrationId],
                    canApprove = !event.isFull,
                    isBusy = isBusy,
                )
            }
            .toList()

        return UiState(
            isLoading = false,
            eventTitle = event.title,
            items = items,
            counts = registrations.groupingBy { it.status }.eachCount(),
            total = registrations.size,
            capacity = event.capacity,
            seatsTaken = event.occupiedCount,
            freeSeats = event.remainingSeats,
            waitlisted = event.waitlistCount,
            isFiltered = q.isNotEmpty() || filter != StatusFilter.ALL,
        )
    }

    private fun statusOrder(status: RegistrationStatus): Int = when (status) {
        RegistrationStatus.REGISTERED -> 0
        RegistrationStatus.ATTENDED -> 1
        RegistrationStatus.WAITLISTED -> 2
        RegistrationStatus.DECLINED -> 3
        RegistrationStatus.CANCELLED -> 4
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = appContainer()
                ParticipantListViewModel(
                    createSavedStateHandle(),
                    c.eventRepository,
                    c.registrationRepository,
                    c.authRepository,
                )
            }
        }
    }
}
