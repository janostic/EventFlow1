package com.eventflow.app.data.repository

import com.eventflow.app.data.model.Event
import kotlinx.coroutines.flow.Flow

sealed interface SaveEventResult {
    data class Success(val event: Event) : SaveEventResult
    data object NotFound : SaveEventResult
    data object NotOwner : SaveEventResult
    data object NotEditable : SaveEventResult
    data object CapacityBelowOccupancy : SaveEventResult
    data object NetworkError : SaveEventResult
    data object PermissionDenied : SaveEventResult
}

interface EventRepository {
    /** Events participants may see: OPEN or CLOSED, sorted by start time. */
    fun observePublishedEvents(): Flow<List<Event>>

    /** Every event [organizerId] created, drafts included, sorted by start time. */
    fun observeOrganizerEvents(organizerId: String): Flow<List<Event>>

    fun observeEvent(eventId: String): Flow<Event?>

    /**
     * Creates the event when [Event.eventId] is blank, otherwise updates it.
     * Seat counters are never taken from [event]; the stored values are kept.
     */
    suspend fun saveEvent(event: Event): SaveEventResult
}
