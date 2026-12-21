package com.eventflow.app.data.firebase

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.RegistrationRepository
import com.eventflow.app.domain.registration.CancellationResult
import com.eventflow.app.domain.registration.RegistrationEngine
import com.eventflow.app.domain.registration.RegistrationError
import com.eventflow.app.domain.registration.RegistrationResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.time.Instant

/**
 * Runs [RegistrationEngine] inside a Firestore transaction: the event (for its
 * counters) and the one registration involved are read, and the new counters
 * and registration are written together or not at all (BR-06, BR-24).
 * Firestore retries the transaction if another device changed the event meanwhile,
 * so two people racing for the last seat cannot both get it.
 *
 * Each participant has one document per event, `registrations/{eventId}_{userId}`;
 * registering again after cancelling overwrites it.
 */
class FirestoreRegistrationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val clock: () -> Instant,
) : RegistrationRepository {

    private val events get() = db.collection(Collections.EVENTS)
    private val registrations get() = db.collection(Collections.REGISTRATIONS)

    /** Organizer view. The rules only allow this query with the organizer's own uid. */
    override fun observeEventRegistrations(eventId: String): Flow<List<Registration>> {
        val organizerId = auth.currentUser?.uid ?: return flowOf(emptyList())
        return registrations
            .whereEqualTo("eventId", eventId)
            .whereEqualTo("organizerId", organizerId)
            .observe(emptyList()) { it.toRegistrations() }
    }

    override fun observeUserRegistrations(userId: String): Flow<List<Registration>> =
        registrations.whereEqualTo("userId", userId)
            .observe(emptyList()) { it.toRegistrations() }

    override suspend fun register(eventId: String, user: User): RegistrationResult =
        transact(eventId, registrationDocId(eventId, user.uid)) { event, regs, id ->
            RegistrationEngine.register(event, user, regs, clock(), id)
        }

    override suspend fun joinWaitlist(eventId: String, user: User): RegistrationResult =
        transact(eventId, registrationDocId(eventId, user.uid)) { event, regs, id ->
            RegistrationEngine.joinWaitlist(event, user, regs, clock(), id)
        }

    override suspend fun approve(eventId: String, registrationId: String, organizer: User): RegistrationResult =
        transact(eventId, registrationId) { event, regs, id ->
            RegistrationEngine.approve(event, regs, id, organizer, clock())
        }

    override suspend fun decline(eventId: String, registrationId: String, organizer: User): RegistrationResult =
        transact(eventId, registrationId) { event, regs, id ->
            RegistrationEngine.decline(event, regs, id, organizer, clock())
        }

    override suspend fun cancel(eventId: String, registrationId: String, user: User): CancellationResult = try {
        db.runTransaction { tx ->
            val (event, regs) = read(tx, eventId, registrationId)
                ?: return@runTransaction CancellationResult.Failure(RegistrationError.EVENT_NOT_FOUND)
            val result = RegistrationEngine.cancel(event, regs, registrationId, user, clock())
            if (result is CancellationResult.Success) write(tx, result.event, result.cancelled)
            result
        }.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CancellationResult.Failure(e.toRegistrationError())
    }

    private suspend fun transact(
        eventId: String,
        registrationId: String,
        operation: (Event, List<Registration>, String) -> RegistrationResult,
    ): RegistrationResult = try {
        db.runTransaction { tx ->
            val (event, regs) = read(tx, eventId, registrationId)
                ?: return@runTransaction RegistrationResult.Failure(RegistrationError.EVENT_NOT_FOUND)
            val result = operation(event, regs, registrationId)
            if (result is RegistrationResult.Success) write(tx, result.event, result.registration)
            result
        }.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        RegistrationResult.Failure(e.toRegistrationError())
    }

    /** The event and the (zero or one) registration the operation touches; null if the event is gone. */
    private fun read(tx: Transaction, eventId: String, registrationId: String): Pair<Event, List<Registration>>? {
        val eventSnapshot = tx.get(events.document(eventId))
        if (!eventSnapshot.exists()) return null
        val regSnapshot = tx.get(registrations.document(registrationId))
        val regs = if (regSnapshot.exists()) listOf(regSnapshot.toRegistration()) else emptyList()
        return eventSnapshot.toEvent() to regs
    }

    private fun write(tx: Transaction, event: Event, registration: Registration) {
        tx.update(events.document(event.eventId), event.countersToFirestore())
        tx.set(registrations.document(registration.registrationId), registration.toFirestore(event.organizerId))
    }
}
