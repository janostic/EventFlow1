package com.eventflow.app.data.model

import java.time.Instant

enum class RegistrationStatus {
    REGISTERED,
    WAITLISTED,
    CANCELLED,
    ATTENDED;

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
    /** Set only for waitlist entries; lower numbers are promoted first. */
    val queueSequence: Long? = null,
    /** When the participant registered or joined the waitlist. */
    val registeredAt: Instant,
    val promotedAt: Instant? = null,
    val cancelledAt: Instant? = null,
    val attendedAt: Instant? = null,
    val markedBy: String? = null,
)
