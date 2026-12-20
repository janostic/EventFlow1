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
import com.eventflow.app.navigation.AppNavigator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class StatusFilter(val status: RegistrationStatus?) {
    ALL(null),
    REGISTERED(RegistrationStatus.REGISTERED),
    WAITLISTED(RegistrationStatus.WAITLISTED),
    CANCELLED(RegistrationStatus.CANCELLED),
    ATTENDED(RegistrationStatus.ATTENDED),
}

data class ParticipantItem(val registration: Registration, val waitlistPosition: Int?)

class ParticipantListViewModel(
    savedStateHandle: SavedStateHandle,
    eventRepository: EventRepository,
    registrationRepository: RegistrationRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = true,
        @StringRes val error: Int? = null,
        val eventTitle: String = "",
        val items: List<ParticipantItem> = emptyList(),
        val counts: Map<RegistrationStatus, Int> = emptyMap(),
        val total: Int = 0,
        val isFiltered: Boolean = false,
    )

    private val eventId: String =
        checkNotNull(savedStateHandle.get<String>(AppNavigator.EXTRA_EVENT_ID)) { "Missing event id" }
    private val user: User = requireNotNull(authRepository.currentUser.value) { "No signed-in user" }
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(StatusFilter.ALL)

    val uiState: StateFlow<UiState> = combine(
        eventRepository.observeEvent(eventId),
        registrationRepository.observeEventRegistrations(eventId),
        query,
        filter,
    ) { event, registrations, q, f -> buildState(event, registrations, q, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun onQueryChanged(value: String) {
        query.value = value
    }

    fun onFilterChanged(value: StatusFilter) {
        filter.value = value
    }

    private fun buildState(
        event: Event?,
        registrations: List<Registration>,
        query: String,
        filter: StatusFilter,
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
            .map { ParticipantItem(it, waitlistPositions[it.registrationId]) }
            .toList()

        return UiState(
            isLoading = false,
            eventTitle = event.title,
            items = items,
            counts = registrations.groupingBy { it.status }.eachCount(),
            total = registrations.size,
            isFiltered = q.isNotEmpty() || filter != StatusFilter.ALL,
        )
    }

    private fun statusOrder(status: RegistrationStatus): Int = when (status) {
        RegistrationStatus.REGISTERED -> 0
        RegistrationStatus.ATTENDED -> 1
        RegistrationStatus.WAITLISTED -> 2
        RegistrationStatus.CANCELLED -> 3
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
