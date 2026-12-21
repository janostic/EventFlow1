package com.eventflow.app.data.firebase

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import com.eventflow.app.domain.registration.RegistrationError
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import java.time.Instant

/**
 * Firestore layout (field names must match firestore.rules):
 *
 *  users/{uid}                          one profile per Firebase Auth account
 *  events/{eventId}                     events, with denormalised seat counters
 *  registrations/{eventId}_{userId}     one record per participant per event
 *
 * Enums are stored by name, instants as Firestore Timestamps. Mapping is done
 * by hand (no reflection) so R8 in release builds cannot break it.
 */
internal object Collections {
    const val USERS = "users"
    const val EVENTS = "events"
    const val REGISTRATIONS = "registrations"
}

internal fun registrationDocId(eventId: String, userId: String) = "${eventId}_$userId"

internal fun Instant.toTimestamp() = Timestamp(epochSecond, nano)

private fun Timestamp.toInstant(): Instant = Instant.ofEpochSecond(seconds, nanoseconds.toLong())

private fun DocumentSnapshot.instant(field: String): Instant? = getTimestamp(field)?.toInstant()

private fun DocumentSnapshot.requireInstant(field: String): Instant =
    instant(field) ?: error("${reference.path}: missing $field")

private inline fun <reified T : Enum<T>> DocumentSnapshot.enumValue(field: String): T =
    enumValueOf(getString(field) ?: error("${reference.path}: missing $field"))

// ---- users/{uid} ----

internal fun User.toFirestore(): Map<String, Any?> = mapOf(
    "fullName" to fullName,
    "email" to email,
    "contactNumber" to contactNumber,
    "role" to role.name,
    "isActive" to isActive,
    "createdAt" to createdAt.toTimestamp(),
)

internal fun DocumentSnapshot.toUser(): User = User(
    uid = id,
    fullName = getString("fullName").orEmpty(),
    email = getString("email").orEmpty(),
    contactNumber = getString("contactNumber").orEmpty(),
    role = enumValue<Role>("role"),
    isActive = getBoolean("isActive") ?: true,
    createdAt = requireInstant("createdAt"),
)

// ---- events/{eventId} ----

internal fun Event.toFirestore(): Map<String, Any?> = mapOf(
    "title" to title,
    "description" to description,
    "venue" to venue,
    "startAt" to startAt.toTimestamp(),
    "endAt" to endAt.toTimestamp(),
    "capacity" to capacity.toLong(),
    "occupiedCount" to occupiedCount.toLong(),
    "waitlistCount" to waitlistCount.toLong(),
    "waitlistSequence" to waitlistSequence,
    "registrationDeadline" to registrationDeadline.toTimestamp(),
    "cancellationCutoff" to cancellationCutoff.toTimestamp(),
    "status" to status.name,
    "organizerId" to organizerId,
    "createdAt" to createdAt.toTimestamp(),
    "updatedAt" to updatedAt.toTimestamp(),
    "publishedAt" to publishedAt?.toTimestamp(),
    "cancelledAt" to cancelledAt?.toTimestamp(),
    "isSample" to isSample,
)

/** Only the counters, for registration transactions. */
internal fun Event.countersToFirestore(): Map<String, Any> = mapOf(
    "occupiedCount" to occupiedCount.toLong(),
    "waitlistCount" to waitlistCount.toLong(),
    "waitlistSequence" to waitlistSequence,
)

internal fun DocumentSnapshot.toEvent(): Event = Event(
    eventId = id,
    title = getString("title").orEmpty(),
    description = getString("description").orEmpty(),
    venue = getString("venue").orEmpty(),
    startAt = requireInstant("startAt"),
    endAt = requireInstant("endAt"),
    capacity = (getLong("capacity") ?: 0L).toInt(),
    occupiedCount = (getLong("occupiedCount") ?: 0L).toInt(),
    waitlistCount = (getLong("waitlistCount") ?: 0L).toInt(),
    waitlistSequence = getLong("waitlistSequence") ?: 0L,
    registrationDeadline = requireInstant("registrationDeadline"),
    cancellationCutoff = requireInstant("cancellationCutoff"),
    status = enumValue<EventStatus>("status"),
    organizerId = getString("organizerId").orEmpty(),
    createdAt = requireInstant("createdAt"),
    updatedAt = requireInstant("updatedAt"),
    publishedAt = instant("publishedAt"),
    cancelledAt = instant("cancelledAt"),
    isSample = getBoolean("isSample") ?: false,
)

/** Skips documents that do not parse instead of failing the whole list. */
internal fun List<DocumentSnapshot>.toEvents(): List<Event> =
    mapNotNull { runCatching { it.toEvent() }.getOrNull() }.sortedBy { it.startAt }

// ---- registrations/{eventId}_{userId} ----

/** [organizerId] is copied from the event so organizers can query their participants. */
internal fun Registration.toFirestore(organizerId: String): Map<String, Any?> = mapOf(
    "registrationId" to registrationId,
    "eventId" to eventId,
    "userId" to userId,
    "organizerId" to organizerId,
    "participantName" to participantName,
    "status" to status.name,
    "queueSequence" to queueSequence,
    "registeredAt" to registeredAt.toTimestamp(),
    "promotedAt" to promotedAt?.toTimestamp(),
    "cancelledAt" to cancelledAt?.toTimestamp(),
    "attendedAt" to attendedAt?.toTimestamp(),
    "declinedAt" to declinedAt?.toTimestamp(),
    "markedBy" to markedBy,
)

internal fun DocumentSnapshot.toRegistration(): Registration = Registration(
    registrationId = id,
    eventId = getString("eventId").orEmpty(),
    userId = getString("userId").orEmpty(),
    participantName = getString("participantName").orEmpty(),
    status = enumValue<RegistrationStatus>("status"),
    queueSequence = getLong("queueSequence"),
    registeredAt = requireInstant("registeredAt"),
    promotedAt = instant("promotedAt"),
    cancelledAt = instant("cancelledAt"),
    attendedAt = instant("attendedAt"),
    declinedAt = instant("declinedAt"),
    markedBy = getString("markedBy"),
)

internal fun List<DocumentSnapshot>.toRegistrations(): List<Registration> =
    mapNotNull { runCatching { it.toRegistration() }.getOrNull() }

// ---- errors ----

internal fun Throwable.isPermissionDenied() =
    this is FirebaseFirestoreException && code == FirebaseFirestoreException.Code.PERMISSION_DENIED

internal fun Throwable.isNetworkProblem() =
    this is FirebaseNetworkException ||
        (this is FirebaseFirestoreException && code == FirebaseFirestoreException.Code.UNAVAILABLE)

internal fun Throwable.toRegistrationError(): RegistrationError =
    if (isPermissionDenied()) RegistrationError.PERMISSION_DENIED else RegistrationError.NETWORK_ERROR
