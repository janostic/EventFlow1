package com.eventflow.app.data.model

import java.time.Instant

enum class EventStatus {
    /** Being prepared; not visible to participants. */
    DRAFT,

    /** Published; accepts registrations while other rules allow. */
    OPEN,

    /** Published but no longer accepts new registrations. */
    CLOSED,

    /** Will not take place. Records are kept for history and reports. */
    CANCELLED,
}

/**
 * A community event. Maps to `events/{eventId}` in Firestore (Phase 2).
 *
 * The three counters are denormalised so the event list can show seats
 * without reading every registration. They are changed only by
 * [com.eventflow.app.domain.registration.RegistrationEngine], inside the
 * same atomic operation that changes the registration.
 */
data class Event(
    val eventId: String,
    val title: String,
    val description: String,
    val venue: String,
    val startAt: Instant,
    val endAt: Instant,
    val capacity: Int,
    /** Registrations with status REGISTERED or ATTENDED. */
    val occupiedCount: Int = 0,
    /** Registrations with status WAITLISTED. */
    val waitlistCount: Int = 0,
    /** Last queue number handed out; gives the waitlist a fixed first-come order. */
    val waitlistSequence: Long = 0,
    val registrationDeadline: Instant,
    val cancellationCutoff: Instant,
    val status: EventStatus,
    val organizerId: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val publishedAt: Instant? = null,
    val cancelledAt: Instant? = null,
    /** True only for Phase 1 sample data, so it can never be mistaken for real records. */
    val isSample: Boolean = false,
) {
    val remainingSeats: Int get() = (capacity - occupiedCount).coerceAtLeast(0)
    val isFull: Boolean get() = occupiedCount >= capacity

    /**
     * Whether a newcomer may take a seat directly. While anyone is waitlisted,
     * free seats are held for the organizer to give out with Approve.
     */
    val acceptsDirectRegistration: Boolean get() = !isFull && waitlistCount == 0
}
