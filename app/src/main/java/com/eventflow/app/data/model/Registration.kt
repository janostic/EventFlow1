package com.eventflow.app.data.model

import java.time.Instant

enum class RegistrationStatus {
    REGISTERED,
    WAITLISTED,
    CANCELLED,
    ATTENDED,

    /** Removed from the waitlist by the organizer; cannot rejoin this event's waitlist. */
    DECLINED;

    /** Active registrations block a second registration for the same event (BR-05). */
    val isActive: Boolean get() = this == REGISTERED || this == WAITLISTED

    /** Registered and attended participants hold a seat (BR-11, BR-12, BR-13). */
    val occupiesSeat: Boolean get() = this == REGISTERED || this == ATTENDED
}

/**
 * One participant's seat or waitlist place for one event.
 * Maps to `events/{eventId}/registrations/{registrationId}` in Firestore.
 * Documents are never deleted; cancellation only changes [status] (BR-22).
 */
data class Registration(
    val registrationId: String,
    val eventId: String,
    val userId: String,
    /** Copied from the user profile so organizer lists need no extra reads. */
    val participantName: String,
    val status: RegistrationStatus,
    /** Set only for waitlist entries; gives the waitlist its first-come order. */
    val queueSequence: Long? = null,
    /** When the participant registered or joined the waitlist. */
    val registeredAt: Instant,
    /** When the organizer approved this waitlist entry. */
    val promotedAt: Instant? = null,
    val cancelledAt: Instant? = null,
    val attendedAt: Instant? = null,
    /** When the organizer declined this waitlist entry. */
    val declinedAt: Instant? = null,
    /** uid of the organizer who approved, declined or marked attendance. */
    val markedBy: String? = null,
)
