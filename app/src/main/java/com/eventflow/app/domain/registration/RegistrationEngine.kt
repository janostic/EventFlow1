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
    WAITLIST_DECLINED,
    EVENT_FULL,
    SEATS_AVAILABLE,
    REGISTRATION_NOT_FOUND,
    NOT_OWNER,
    NOT_ACTIVE,
    CANCELLATION_CUTOFF_PASSED,
    NOT_EVENT_ORGANIZER,
    NOT_WAITLISTED,
    NO_FREE_SEAT,

    /** Firebase mode only: the server could not be reached. */
    NETWORK_ERROR,

    /** Firebase mode only: the security rules refused the write. */
    PERMISSION_DENIED,
}

sealed interface RegistrationResult {
    /** [event] carries the updated counters; save it together with [registration]. */
    data class Success(val event: Event, val registration: Registration) : RegistrationResult
    data class Failure(val error: RegistrationError) : RegistrationResult
}

sealed interface CancellationResult {
    data class Success(val event: Event, val cancelled: Registration) : CancellationResult
    data class Failure(val error: RegistrationError) : CancellationResult
}

/**
 * The registration rules, as pure functions.
 *
 * Every function takes the current state and returns the new state without
 * saving anything. The caller must run it inside one atomic operation (a lock
 * in Phase 1, a Firestore transaction later), so the counters and the
 * registration change together or not at all (BR-24).
 *
 * Waitlist policy: seats are never handed out automatically. A seat freed by a
 * cancellation or a capacity increase stays open, and the organizer chooses who
 * gets it with [approve]. While anyone is waitlisted, newcomers join the
 * waitlist instead of taking the free seat ([Event.acceptsDirectRegistration]).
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

        val mine = eventRegistrations.filter { it.eventId == event.eventId && it.userId == user.uid }
        val active = mine.firstOrNull { it.status.isActive }
        if (active != null) {
            return if (active.status == RegistrationStatus.WAITLISTED) {
                RegistrationError.ALREADY_WAITLISTED
            } else {
                RegistrationError.ALREADY_REGISTERED
            }
        }
        // The organizer's decision stands: a declined participant cannot try again.
        if (mine.any { it.status == RegistrationStatus.DECLINED }) return RegistrationError.WAITLIST_DECLINED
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
        if (!event.acceptsDirectRegistration) return RegistrationResult.Failure(RegistrationError.EVENT_FULL)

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
        if (event.acceptsDirectRegistration) return RegistrationResult.Failure(RegistrationError.SEATS_AVAILABLE)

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
     * Cancels the actor's own registration (BR-08, BR-09). A released seat stays
     * free for the organizer to give out with [approve]. A waitlisted participant
     * may leave the waitlist at any time; this releases no seat.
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
            )
        }

        if (!now.isBefore(event.cancellationCutoff)) {
            return CancellationResult.Failure(RegistrationError.CANCELLATION_CUTOFF_PASSED)
        }

        return CancellationResult.Success(
            event = event.copy(occupiedCount = (event.occupiedCount - 1).coerceAtLeast(0)),
            cancelled = cancelled,
        )
    }

    /**
     * The organizer gives a free seat to a waitlisted participant, in any order.
     * Refused when no seat is free: capacity is never exceeded.
     */
    fun approve(
        event: Event,
        eventRegistrations: List<Registration>,
        registrationId: String,
        organizer: User,
        now: Instant,
    ): RegistrationResult {
        waitlistDecisionError(event, eventRegistrations, registrationId, organizer)
            ?.let { return RegistrationResult.Failure(it) }
        if (!now.isBefore(event.startAt)) return RegistrationResult.Failure(RegistrationError.EVENT_STARTED)
        if (event.isFull) return RegistrationResult.Failure(RegistrationError.NO_FREE_SEAT)

        val registration = eventRegistrations.first { it.registrationId == registrationId }
        return RegistrationResult.Success(
            event = event.copy(
                occupiedCount = event.occupiedCount + 1,
                waitlistCount = (event.waitlistCount - 1).coerceAtLeast(0),
            ),
            registration = registration.copy(
                status = RegistrationStatus.REGISTERED,
                promotedAt = now,
                markedBy = organizer.uid,
            ),
        )
    }

    /** The organizer removes a waitlisted participant. Allowed whether or not a seat is free. */
    fun decline(
        event: Event,
        eventRegistrations: List<Registration>,
        registrationId: String,
        organizer: User,
        now: Instant,
    ): RegistrationResult {
        waitlistDecisionError(event, eventRegistrations, registrationId, organizer)
            ?.let { return RegistrationResult.Failure(it) }

        val registration = eventRegistrations.first { it.registrationId == registrationId }
        return RegistrationResult.Success(
            event = event.copy(waitlistCount = (event.waitlistCount - 1).coerceAtLeast(0)),
            registration = registration.copy(
                status = RegistrationStatus.DECLINED,
                declinedAt = now,
                markedBy = organizer.uid,
            ),
        )
    }

    /** 1-based position in the waitlist, or null if [registration] is not waitlisted. */
    fun waitlistPosition(eventRegistrations: List<Registration>, registration: Registration): Int? {
        val sequence = registration.queueSequence
        if (registration.status != RegistrationStatus.WAITLISTED || sequence == null) return null
        return eventRegistrations.count {
            it.status == RegistrationStatus.WAITLISTED && (it.queueSequence ?: Long.MAX_VALUE) < sequence
        } + 1
    }

    /** Shared checks for [approve] and [decline]; null when the decision is allowed. */
    private fun waitlistDecisionError(
        event: Event,
        eventRegistrations: List<Registration>,
        registrationId: String,
        organizer: User,
    ): RegistrationError? {
        if (organizer.role != Role.ORGANIZER || event.organizerId != organizer.uid) {
            return RegistrationError.NOT_EVENT_ORGANIZER
        }
        if (event.status == EventStatus.CANCELLED) return RegistrationError.EVENT_CANCELLED
        val registration = eventRegistrations.firstOrNull {
            it.registrationId == registrationId && it.eventId == event.eventId
        } ?: return RegistrationError.REGISTRATION_NOT_FOUND
        if (registration.status != RegistrationStatus.WAITLISTED) return RegistrationError.NOT_WAITLISTED
        return null
    }
}
