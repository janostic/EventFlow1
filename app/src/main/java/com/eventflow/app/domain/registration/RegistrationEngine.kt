package com.eventflow.app.domain.registration

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import java.time.Instant

enum class RegistrationError {
    ACCOUNT_INACTIVE,
    ROLE_NOT_ALLOWED,
    EVENT_NOT_FOUND,
    EVENT_NOT_OPEN,
    EVENT_CANCELLED,
    EVENT_STARTED,
    DEADLINE_PASSED,
    ALREADY_REGISTERED,
    ALREADY_WAITLISTED,
    EVENT_FULL,
    SEATS_AVAILABLE,
    REGISTRATION_NOT_FOUND,
    NOT_OWNER,
    NOT_ACTIVE,
    CANCELLATION_CUTOFF_PASSED,
}

sealed interface RegistrationResult {
    /** [event] carries the updated counters; save it together with [registration]. */
    data class Success(val event: Event, val registration: Registration) : RegistrationResult
    data class Failure(val error: RegistrationError) : RegistrationResult
}

sealed interface CancellationResult {
    /** [promoted] is the waitlisted registration that received the released seat, if any. */
    data class Success(
        val event: Event,
        val cancelled: Registration,
        val promoted: Registration?,
    ) : CancellationResult

    data class Failure(val error: RegistrationError) : CancellationResult
}

/**
 * The registration rules, as pure functions.
 *
 * Every function takes the current state and returns the new state without
 * saving anything. The caller must run it inside one atomic operation (a lock
 * in Phase 1, a Firestore transaction later), so the counters and the
 * registration change together or not at all (BR-24).
 */
object RegistrationEngine {

    /** Checks 2–8 of the registration engine. Capacity is checked separately. */
    fun checkEligibility(
        event: Event,
        user: User,
        eventRegistrations: List<Registration>,
        now: Instant,
    ): RegistrationError? {
        if (!user.isActive) return RegistrationError.ACCOUNT_INACTIVE
        if (user.role != Role.PARTICIPANT) return RegistrationError.ROLE_NOT_ALLOWED
        if (event.status == EventStatus.CANCELLED) return RegistrationError.EVENT_CANCELLED
        if (event.status != EventStatus.OPEN) return RegistrationError.EVENT_NOT_OPEN
        if (!now.isBefore(event.startAt)) return RegistrationError.EVENT_STARTED
        if (!now.isBefore(event.registrationDeadline)) return RegistrationError.DEADLINE_PASSED

        val active = eventRegistrations.firstOrNull {
            it.eventId == event.eventId && it.userId == user.uid && it.status.isActive
        }
        if (active != null) {
            return if (active.status == RegistrationStatus.WAITLISTED) {
                RegistrationError.ALREADY_WAITLISTED
            } else {
                RegistrationError.ALREADY_REGISTERED
            }
        }
        return null
    }

    fun register(
        event: Event,
        user: User,
        eventRegistrations: List<Registration>,
        now: Instant,
        registrationId: String,
    ): RegistrationResult {
        checkEligibility(event, user, eventRegistrations, now)?.let { return RegistrationResult.Failure(it) }
        if (event.isFull) return RegistrationResult.Failure(RegistrationError.EVENT_FULL)

        val registration = Registration(
            registrationId = registrationId,
            eventId = event.eventId,
            userId = user.uid,
            participantName = user.fullName,
            status = RegistrationStatus.REGISTERED,
            registeredAt = now,
        )
        return RegistrationResult.Success(
            event = event.copy(occupiedCount = event.occupiedCount + 1),
            registration = registration,
        )
    }

    fun joinWaitlist(
        event: Event,
        user: User,
        eventRegistrations: List<Registration>,
        now: Instant,
        registrationId: String,
    ): RegistrationResult {
        checkEligibility(event, user, eventRegistrations, now)?.let { return RegistrationResult.Failure(it) }
        if (!event.isFull) return RegistrationResult.Failure(RegistrationError.SEATS_AVAILABLE)

        val sequence = event.waitlistSequence + 1
        val registration = Registration(
            registrationId = registrationId,
            eventId = event.eventId,
            userId = user.uid,
            participantName = user.fullName,
            status = RegistrationStatus.WAITLISTED,
            queueSequence = sequence,
            registeredAt = now,
        )
        return RegistrationResult.Success(
            event = event.copy(waitlistCount = event.waitlistCount + 1, waitlistSequence = sequence),
            registration = registration,
        )
    }

    /**
     * Cancels the actor's own registration (BR-08, BR-09) and, when a seat is
     * released, promotes the earliest waitlisted participant (BR-10).
     * A waitlisted participant may leave the waitlist at any time; this releases no seat.
     */
    fun cancel(
        event: Event,
        eventRegistrations: List<Registration>,
        registrationId: String,
        actor: User,
        now: Instant,
    ): CancellationResult {
        val registration = eventRegistrations.firstOrNull { it.registrationId == registrationId }
            ?: return CancellationResult.Failure(RegistrationError.REGISTRATION_NOT_FOUND)
        if (registration.userId != actor.uid) return CancellationResult.Failure(RegistrationError.NOT_OWNER)
        if (!registration.status.isActive) return CancellationResult.Failure(RegistrationError.NOT_ACTIVE)

        val cancelled = registration.copy(status = RegistrationStatus.CANCELLED, cancelledAt = now)

        if (registration.status == RegistrationStatus.WAITLISTED) {
            return CancellationResult.Success(
                event = event.copy(waitlistCount = (event.waitlistCount - 1).coerceAtLeast(0)),
                cancelled = cancelled,
                promoted = null,
            )
        }

        if (!now.isBefore(event.cancellationCutoff)) {
            return CancellationResult.Failure(RegistrationError.CANCELLATION_CUTOFF_PASSED)
        }

        var updated = event.copy(occupiedCount = (event.occupiedCount - 1).coerceAtLeast(0))
        val next = nextInQueue(eventRegistrations, excludingId = registration.registrationId)
        val promoted = if (next != null && canPromote(updated, now)) {
            next.copy(status = RegistrationStatus.REGISTERED, promotedAt = now)
        } else {
            null
        }
        if (promoted != null) {
            updated = updated.copy(
                occupiedCount = updated.occupiedCount + 1,
                waitlistCount = (updated.waitlistCount - 1).coerceAtLeast(0),
            )
        }
        return CancellationResult.Success(updated, cancelled, promoted)
    }

    /** 1-based position in the waitlist, or null if [registration] is not waitlisted. */
    fun waitlistPosition(eventRegistrations: List<Registration>, registration: Registration): Int? {
        val sequence = registration.queueSequence
        if (registration.status != RegistrationStatus.WAITLISTED || sequence == null) return null
        return eventRegistrations.count {
            it.status == RegistrationStatus.WAITLISTED && (it.queueSequence ?: Long.MAX_VALUE) < sequence
        } + 1
    }

    private fun nextInQueue(registrations: List<Registration>, excludingId: String): Registration? =
        registrations
            .filter { it.status == RegistrationStatus.WAITLISTED && it.registrationId != excludingId }
            .minByOrNull { it.queueSequence ?: Long.MAX_VALUE }

    private fun canPromote(event: Event, now: Instant): Boolean =
        event.status == EventStatus.OPEN && now.isBefore(event.startAt) && event.occupiedCount < event.capacity
}
