package com.eventflow.app.data.local

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.repository.EventRepository
import com.eventflow.app.data.repository.SaveEventResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class LocalEventRepository(
    private val store: LocalDataStore,
    private val latencyMs: Long = 300,
) : EventRepository {

    override fun observePublishedEvents(): Flow<List<Event>> =
        store.events.map { events ->
            events.values
                .filter { it.status == EventStatus.OPEN || it.status == EventStatus.CLOSED }
                .sortedBy { it.startAt }
        }

    override fun observeOrganizerEvents(organizerId: String): Flow<List<Event>> =
        store.events.map { events ->
            events.values.filter { it.organizerId == organizerId }.sortedBy { it.startAt }
        }

    override fun observeEvent(eventId: String): Flow<Event?> =
        store.events.map { it[eventId] }.distinctUntilChanged()

    override suspend fun saveEvent(event: Event): SaveEventResult {
        delay(latencyMs)
        return store.mutex.withLock {
            val existing = event.eventId.takeIf { it.isNotBlank() }?.let { store.events.value[it] }

            val toSave = if (existing == null) {
                if (event.eventId.isNotBlank()) return@withLock SaveEventResult.NotFound
                event.copy(
                    eventId = "local-event-${UUID.randomUUID()}",
                    occupiedCount = 0,
                    waitlistCount = 0,
                    waitlistSequence = 0,
                    isSample = false,
                )
            } else {
                if (existing.organizerId != event.organizerId) return@withLock SaveEventResult.NotOwner
                if (existing.status == EventStatus.CANCELLED) return@withLock SaveEventResult.NotEditable
                // Re-checked under the lock: a registration may have arrived meanwhile (BR-21).
                if (event.capacity < existing.occupiedCount) return@withLock SaveEventResult.CapacityBelowOccupancy
                // Extra seats from a raised capacity stay free until the organizer
                // approves people from the waitlist (see RegistrationEngine).
                event.copy(
                    occupiedCount = existing.occupiedCount,
                    waitlistCount = existing.waitlistCount,
                    waitlistSequence = existing.waitlistSequence,
                    createdAt = existing.createdAt,
                    isSample = existing.isSample,
                )
            }
            store.events.update { it + (toSave.eventId to toSave) }
            SaveEventResult.Success(toSave)
        }
    }
}
