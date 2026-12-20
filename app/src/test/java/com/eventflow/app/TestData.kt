package com.eventflow.app

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import java.time.Duration
import java.time.Instant

/** Shared fixtures. All times are relative to [NOW] so tests never depend on the real clock. */
object TestData {
    val NOW: Instant = Instant.parse("2027-03-01T00:00:00Z")

    fun participant(n: Int, active: Boolean = true) = User(
        uid = "p$n",
        fullName = "Participant $n",
        email = "p$n@test.local",
        role = Role.PARTICIPANT,
        isActive = active,
        createdAt = NOW,
    )

    val organizer = User(uid = "org", fullName = "Organizer", email = "org@test.local", role = Role.ORGANIZER, createdAt = NOW)

    fun event(
        capacity: Int = 10,
        occupied: Int = 0,
        waitlistCount: Int = 0,
        waitlistSequence: Long = 0,
        status: EventStatus = EventStatus.OPEN,
        start: Instant = NOW.plus(Duration.ofDays(10)),
        deadline: Instant = start.minus(Duration.ofDays(2)),
        cutoff: Instant = start.minus(Duration.ofHours(24)),
    ) = Event(
        eventId = "e1",
        title = "Test event",
        description = "Description",
        venue = "Hall",
        startAt = start,
        endAt = start.plus(Duration.ofHours(3)),
        capacity = capacity,
        occupiedCount = occupied,
        waitlistCount = waitlistCount,
        waitlistSequence = waitlistSequence,
        registrationDeadline = deadline,
        cancellationCutoff = cutoff,
        status = status,
        organizerId = organizer.uid,
        createdAt = NOW,
        updatedAt = NOW,
    )

    fun registration(
        id: String,
        user: User,
        status: RegistrationStatus,
        queue: Long? = null,
    ) = Registration(
        registrationId = id,
        eventId = "e1",
        userId = user.uid,
        participantName = user.fullName,
        status = status,
        queueSequence = queue,
        registeredAt = NOW,
    )
}
