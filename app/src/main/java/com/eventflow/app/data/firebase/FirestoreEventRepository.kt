package com.eventflow.app.data.firebase

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.repository.EventRepository
import com.eventflow.app.data.repository.SaveEventResult
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

class FirestoreEventRepository(private val db: FirebaseFirestore) : EventRepository {

    private val events get() = db.collection(Collections.EVENTS)

    // Sorting happens on the device so no composite index is needed.
    override fun observePublishedEvents(): Flow<List<Event>> =
        events.whereIn("status", listOf(EventStatus.OPEN.name, EventStatus.CLOSED.name))
            .observe(emptyList()) { it.toEvents() }

    override fun observeOrganizerEvents(organizerId: String): Flow<List<Event>> =
        events.whereEqualTo("organizerId", organizerId)
            .observe(emptyList()) { it.toEvents() }

    override fun observeEvent(eventId: String): Flow<Event?> =
        events.document(eventId).observe { it.toEvent() }.distinctUntilChanged()

    /**
     * Same rules as the local repository, inside a transaction so a registration
     * arriving meanwhile cannot slip under a lowered capacity (BR-21).
     */
    override suspend fun saveEvent(event: Event): SaveEventResult = try {
        db.runTransaction { tx ->
            if (event.eventId.isBlank()) {
                val ref = events.document()
                val created = event.copy(
                    eventId = ref.id,
                    occupiedCount = 0,
                    waitlistCount = 0,
                    waitlistSequence = 0,
                    isSample = false,
                )
                tx.set(ref, created.toFirestore())
                return@runTransaction SaveEventResult.Success(created)
            }

            val ref = events.document(event.eventId)
            val snapshot = tx.get(ref)
            if (!snapshot.exists()) return@runTransaction SaveEventResult.NotFound
            val existing = snapshot.toEvent()
            when {
                existing.organizerId != event.organizerId -> SaveEventResult.NotOwner
                existing.status == EventStatus.CANCELLED -> SaveEventResult.NotEditable
                event.capacity < existing.occupiedCount -> SaveEventResult.CapacityBelowOccupancy
                else -> {
                    val updated = event.copy(
                        occupiedCount = existing.occupiedCount,
                        waitlistCount = existing.waitlistCount,
                        waitlistSequence = existing.waitlistSequence,
                        createdAt = existing.createdAt,
                        isSample = existing.isSample,
                    )
                    tx.set(ref, updated.toFirestore())
                    SaveEventResult.Success(updated)
                }
            }
        }.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e.isPermissionDenied()) SaveEventResult.PermissionDenied else SaveEventResult.NetworkError
    }
}
