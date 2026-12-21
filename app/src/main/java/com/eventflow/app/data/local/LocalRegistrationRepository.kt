package com.eventflow.app.data.local

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.RegistrationRepository
import com.eventflow.app.domain.registration.CancellationResult
import com.eventflow.app.domain.registration.RegistrationEngine
import com.eventflow.app.domain.registration.RegistrationError
import com.eventflow.app.domain.registration.RegistrationResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID

/**
 * Runs [RegistrationEngine] while holding the store's lock, then saves the
 * new event counters and registrations together. Two participants racing for
 * the last seat are therefore handled one after the other (BR-06).
 */
class LocalRegistrationRepository(
    private val store: LocalDataStore,
    private val clock: () -> Instant,
    private val latencyMs: Long = 300,
) : RegistrationRepository {

    override fun observeEventRegistrations(eventId: String): Flow<List<Registration>> =
        store.registrations.map { list -> list.filter { it.eventId == eventId } }

    override fun observeUserRegistrations(userId: String): Flow<List<Registration>> =
        store.registrations.map { list -> list.filter { it.userId == userId } }

    override suspend fun register(eventId: String, user: User): RegistrationResult =
        applyRegistration(eventId) { event, registrations ->
            RegistrationEngine.register(event, user, registrations, clock(), newId())
        }

    override suspend fun joinWaitlist(eventId: String, user: User): RegistrationResult =
        applyRegistration(eventId) { event, registrations ->
            RegistrationEngine.joinWaitlist(event, user, registrations, clock(), newId())
        }

    override suspend fun cancel(eventId: String, registrationId: String, user: User): CancellationResult {
        delay(latencyMs)
        return store.mutex.withLock {
            val event = store.events.value[eventId]
                ?: return@withLock CancellationResult.Failure(RegistrationError.EVENT_NOT_FOUND)
            val result = RegistrationEngine.cancel(event, registrationsFor(eventId), registrationId, user, clock())
            if (result is CancellationResult.Success) {
                store.events.update { it + (eventId to result.event) }
                replaceRegistration(result.cancelled)
            }
            result
        }
    }

    override suspend fun approve(eventId: String, registrationId: String, organizer: User): RegistrationResult =
        applyRegistration(eventId, isNew = false) { event, registrations ->
            RegistrationEngine.approve(event, registrations, registrationId, organizer, clock())
        }

    override suspend fun decline(eventId: String, registrationId: String, organizer: User): RegistrationResult =
        applyRegistration(eventId, isNew = false) { event, registrations ->
            RegistrationEngine.decline(event, registrations, registrationId, organizer, clock())
        }

    /**
     * Runs [operation] under the lock and saves its result: [isNew] adds the
     * returned registration, otherwise it replaces the stored one with the same id.
     */
    private suspend fun applyRegistration(
        eventId: String,
        isNew: Boolean = true,
        operation: (Event, List<Registration>) -> RegistrationResult,
    ): RegistrationResult {
        delay(latencyMs)
        return store.mutex.withLock {
            val event = store.events.value[eventId]
                ?: return@withLock RegistrationResult.Failure(RegistrationError.EVENT_NOT_FOUND)
            val result = operation(event, registrationsFor(eventId))
            if (result is RegistrationResult.Success) {
                store.events.update { it + (eventId to result.event) }
                if (isNew) {
                    store.registrations.update { it + result.registration }
                } else {
                    replaceRegistration(result.registration)
                }
            }
            result
        }
    }

    private fun replaceRegistration(updated: Registration) {
        store.registrations.update { list ->
            list.map { if (it.registrationId == updated.registrationId) updated else it }
        }
    }

    private fun registrationsFor(eventId: String) =
        store.registrations.value.filter { it.eventId == eventId }

    private fun newId() = "local-reg-${UUID.randomUUID()}"
}
