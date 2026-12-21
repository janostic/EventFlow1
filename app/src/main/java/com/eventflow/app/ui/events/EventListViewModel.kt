package com.eventflow.app.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.eventflow.app.appContainer
import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.EventRepository
import com.eventflow.app.data.repository.RegistrationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Duration
import java.time.Instant

enum class EventFilter { ALL, AVAILABLE, THIS_WEEK }

enum class SeatState { AVAILABLE, FULL, CLOSED }

data class EventListItem(
    val event: Event,
    val seatState: SeatState,
    /** The signed-in participant's own status for this event, if any. */
    val myStatus: RegistrationStatus?,
)

class EventListViewModel(
    eventRepository: EventRepository,
    registrationRepository: RegistrationRepository,
    authRepository: AuthRepository,
    private val clock: () -> Instant,
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = true,
        val items: List<EventListItem> = emptyList(),
        val isFiltered: Boolean = false,
        val hasSampleData: Boolean = false,
    )

    private val user: User = requireNotNull(authRepository.currentUser.value) { "No signed-in user" }
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(EventFilter.ALL)

    val uiState: StateFlow<UiState> = combine(
        eventRepository.observePublishedEvents(),
        registrationRepository.observeUserRegistrations(user.uid),
        query,
        filter,
    ) { events, myRegistrations, q, f -> buildState(events, myRegistrations, q, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun onQueryChanged(value: String) {
        query.value = value
    }

    fun onFilterChanged(value: EventFilter) {
        filter.value = value
    }

    private fun buildState(
        events: List<Event>,
        myRegistrations: List<Registration>,
        query: String,
        filter: EventFilter,
    ): UiState {
        val now = clock()
        val myStatus = myRegistrations
            .filter { it.status != RegistrationStatus.CANCELLED }
            .associate { it.eventId to it.status }

        val items = events.asSequence()
            // Participants see published events only; drafts and cancelled events stay hidden.
            .filter { it.status == EventStatus.OPEN || it.status == EventStatus.CLOSED }
            .filter { it.endAt.isAfter(now) }
            .filter { matchesQuery(it, query) }
            .map { EventListItem(it, seatStateOf(it, now), myStatus[it.eventId]) }
            .filter { matchesFilter(it, filter, now) }
            .toList()

        return UiState(
            isLoading = false,
            items = items,
            isFiltered = query.isNotBlank() || filter != EventFilter.ALL,
            hasSampleData = events.any { it.isSample },
        )
    }

    private fun matchesQuery(event: Event, query: String): Boolean {
        val q = query.trim()
        return q.isEmpty() || event.title.contains(q, ignoreCase = true) || event.venue.contains(q, ignoreCase = true)
    }

    private fun matchesFilter(item: EventListItem, filter: EventFilter, now: Instant): Boolean = when (filter) {
        EventFilter.ALL -> true
        EventFilter.AVAILABLE -> item.seatState == SeatState.AVAILABLE
        EventFilter.THIS_WEEK -> item.event.startAt.isBefore(now.plus(Duration.ofDays(7)))
    }

    private fun seatStateOf(event: Event, now: Instant): SeatState = when {
        event.status != EventStatus.OPEN ||
            !now.isBefore(event.registrationDeadline) ||
            !now.isBefore(event.startAt) -> SeatState.CLOSED
        // Seats held for waitlisted people awaiting approval count as full to newcomers.
        !event.acceptsDirectRegistration -> SeatState.FULL
        else -> SeatState.AVAILABLE
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = appContainer()
                EventListViewModel(c.eventRepository, c.registrationRepository, c.authRepository, c.clock)
            }
        }
    }
}
