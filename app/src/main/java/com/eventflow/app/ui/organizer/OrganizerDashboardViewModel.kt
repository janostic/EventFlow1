package com.eventflow.app.ui.organizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.eventflow.app.appContainer
import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.EventRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class OrganizerDashboardViewModel(
    eventRepository: EventRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = true,
        val events: List<Event> = emptyList(),
        val totalEvents: Int = 0,
        val seatsTaken: Int = 0,
        val waitlisted: Int = 0,
        val hasSampleData: Boolean = false,
    )

    private val user: User = requireNotNull(authRepository.currentUser.value) { "No signed-in user" }

    /** Only events this organizer owns (BR-03); statistics are computed from them. */
    val uiState: StateFlow<UiState> = eventRepository.observeEvents()
        .map { all ->
            val mine = all.filter { it.organizerId == user.uid }
            UiState(
                isLoading = false,
                events = mine,
                totalEvents = mine.size,
                seatsTaken = mine.sumOf { it.occupiedCount },
                waitlisted = mine.sumOf { it.waitlistCount },
                hasSampleData = mine.any { it.isSample },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = appContainer()
                OrganizerDashboardViewModel(c.eventRepository, c.authRepository)
            }
        }
    }
}
