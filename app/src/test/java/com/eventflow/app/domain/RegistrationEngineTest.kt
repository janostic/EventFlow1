package com.eventflow.app.domain

import com.eventflow.app.TestData.NOW
import com.eventflow.app.TestData.event
import com.eventflow.app.TestData.organizer
import com.eventflow.app.TestData.participant
import com.eventflow.app.TestData.registration
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.domain.registration.CancellationResult
import com.eventflow.app.domain.registration.RegistrationEngine
import com.eventflow.app.domain.registration.RegistrationError
import com.eventflow.app.domain.registration.RegistrationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class RegistrationEngineTest {

    private val p1 = participant(1)
    private val p2 = participant(2)
    private val p3 = participant(3)

    private fun failure(result: RegistrationResult) = (result as RegistrationResult.Failure).error
    private fun success(result: RegistrationResult) = result as RegistrationResult.Success

    // --- Registration -------------------------------------------------------------------

    @Test
    fun `register with free seats creates REGISTERED and takes one seat`() {
        val result = success(RegistrationEngine.register(event(capacity = 2), p1, emptyList(), NOW, "r1"))
        assertEquals(RegistrationStatus.REGISTERED, result.registration.status)
        assertEquals(1, result.event.occupiedCount)
    }

    @Test
    fun `duplicate registration is rejected`() {
        val existing = listOf(registration("r1", p1, RegistrationStatus.REGISTERED))
        val result = RegistrationEngine.register(event(occupied = 1), p1, existing, NOW, "r2")
        assertEquals(RegistrationError.ALREADY_REGISTERED, failure(result))
    }

    @Test
    fun `participant may register again after cancelling`() {
        val existing = listOf(registration("r1", p1, RegistrationStatus.CANCELLED))
        assertTrue(RegistrationEngine.register(event(), p1, existing, NOW, "r2") is RegistrationResult.Success)
    }

    @Test
    fun `full event refuses registration and offers waitlist`() {
        val result = RegistrationEngine.register(event(capacity = 1, occupied = 1), p2, emptyList(), NOW, "r2")
        assertEquals(RegistrationError.EVENT_FULL, failure(result))
    }

    @Test
    fun `registration is refused after the deadline`() {
        val e = event(deadline = NOW)
        assertEquals(RegistrationError.DEADLINE_PASSED, failure(RegistrationEngine.register(e, p1, emptyList(), NOW, "r")))
    }

    @Test
    fun `registration is refused once the event has started`() {
        val e = event(start = NOW.minus(Duration.ofMinutes(1)), deadline = NOW.minus(Duration.ofHours(1)))
        assertEquals(RegistrationError.EVENT_STARTED, failure(RegistrationEngine.register(e, p1, emptyList(), NOW, "r")))
    }

    @Test
    fun `only OPEN events accept registrations`() {
        assertEquals(RegistrationError.EVENT_NOT_OPEN, failure(RegistrationEngine.register(event(status = EventStatus.DRAFT), p1, emptyList(), NOW, "r")))
        assertEquals(RegistrationError.EVENT_NOT_OPEN, failure(RegistrationEngine.register(event(status = EventStatus.CLOSED), p1, emptyList(), NOW, "r")))
        assertEquals(RegistrationError.EVENT_CANCELLED, failure(RegistrationEngine.register(event(status = EventStatus.CANCELLED), p1, emptyList(), NOW, "r")))
    }

    @Test
    fun `inactive accounts and non-participants cannot register`() {
        assertEquals(RegistrationError.ACCOUNT_INACTIVE, failure(RegistrationEngine.register(event(), participant(9, active = false), emptyList(), NOW, "r")))
        assertEquals(RegistrationError.ROLE_NOT_ALLOWED, failure(RegistrationEngine.register(event(), organizer, emptyList(), NOW, "r")))
    }

    // --- Waitlist -----------------------------------------------------------------------

    @Test
    fun `joining the waitlist assigns the next queue number without taking a seat`() {
        val result = success(RegistrationEngine.joinWaitlist(event(capacity = 1, occupied = 1, waitlistSequence = 4), p2, emptyList(), NOW, "w"))
        assertEquals(RegistrationStatus.WAITLISTED, result.registration.status)
        assertEquals(5L, result.registration.queueSequence)
        assertEquals(1, result.event.occupiedCount)
        assertEquals(1, result.event.waitlistCount)
        assertEquals(5L, result.event.waitlistSequence)
    }

    @Test
    fun `cannot join waitlist while seats are available`() {
        assertEquals(RegistrationError.SEATS_AVAILABLE, failure(RegistrationEngine.joinWaitlist(event(), p1, emptyList(), NOW, "w")))
    }

    @Test
    fun `duplicate waitlist entry is rejected`() {
        val existing = listOf(registration("w1", p2, RegistrationStatus.WAITLISTED, queue = 1))
        val result = RegistrationEngine.joinWaitlist(event(capacity = 1, occupied = 1, waitlistCount = 1), p2, existing, NOW, "w2")
        assertEquals(RegistrationError.ALREADY_WAITLISTED, failure(result))
    }

    @Test
    fun `waitlist position follows queue order`() {
        val regs = listOf(
            registration("w3", p3, RegistrationStatus.WAITLISTED, queue = 7),
            registration("w2", p2, RegistrationStatus.WAITLISTED, queue = 3),
        )
        assertEquals(1, RegistrationEngine.waitlistPosition(regs, regs[1]))
        assertEquals(2, RegistrationEngine.waitlistPosition(regs, regs[0]))
    }

    // --- Cancellation and promotion ----------------------------------------------------

    @Test
    fun `cancel before cutoff releases the seat`() {
        val regs = listOf(registration("r1", p1, RegistrationStatus.REGISTERED))
        val result = RegistrationEngine.cancel(event(occupied = 1), regs, "r1", p1, NOW) as CancellationResult.Success
        assertEquals(RegistrationStatus.CANCELLED, result.cancelled.status)
        assertEquals(NOW, result.cancelled.cancelledAt)
        assertEquals(0, result.event.occupiedCount)
    }

    @Test
    fun `cancel after cutoff is refused`() {
        val regs = listOf(registration("r1", p1, RegistrationStatus.REGISTERED))
        val result = RegistrationEngine.cancel(event(occupied = 1, cutoff = NOW), regs, "r1", p1, NOW)
        assertEquals(RegistrationError.CANCELLATION_CUTOFF_PASSED, (result as CancellationResult.Failure).error)
    }

    @Test
    fun `cancel leaves the released seat free for the organizer to approve`() {
        val regs = listOf(
            registration("r1", p1, RegistrationStatus.REGISTERED),
            registration("w1", p2, RegistrationStatus.WAITLISTED, queue = 1),
        )
        val e = event(capacity = 1, occupied = 1, waitlistCount = 1, waitlistSequence = 1)
        val result = RegistrationEngine.cancel(e, regs, "r1", p1, NOW) as CancellationResult.Success

        assertEquals(0, result.event.occupiedCount) // no automatic promotion
        assertEquals(1, result.event.waitlistCount)
    }

    @Test
    fun `newcomers cannot take a free seat while people are waitlisted`() {
        val e = event(capacity = 2, occupied = 1, waitlistCount = 1, waitlistSequence = 1)
        assertEquals(RegistrationError.EVENT_FULL, failure(RegistrationEngine.register(e, p3, emptyList(), NOW, "r")))
        val joined = success(RegistrationEngine.joinWaitlist(e, p3, emptyList(), NOW, "w"))
        assertEquals(RegistrationStatus.WAITLISTED, joined.registration.status)
    }

    // --- Organizer approve / decline -----------------------------------------------------

    @Test
    fun `organizer approves any waitlisted person when a seat is free`() {
        val regs = listOf(
            registration("w-early", p2, RegistrationStatus.WAITLISTED, queue = 1),
            registration("w-late", p3, RegistrationStatus.WAITLISTED, queue = 2),
        )
        val e = event(capacity = 2, occupied = 1, waitlistCount = 2, waitlistSequence = 2)

        // Out of queue order on purpose: the organizer chooses.
        val result = success(RegistrationEngine.approve(e, regs, "w-late", organizer, NOW))
        assertEquals(RegistrationStatus.REGISTERED, result.registration.status)
        assertEquals(NOW, result.registration.promotedAt)
        assertEquals(organizer.uid, result.registration.markedBy)
        assertEquals(2, result.event.occupiedCount)
        assertEquals(1, result.event.waitlistCount)
    }

    @Test
    fun `approve is refused when no seat is free`() {
        val regs = listOf(registration("w1", p2, RegistrationStatus.WAITLISTED, queue = 1))
        val e = event(capacity = 1, occupied = 1, waitlistCount = 1, waitlistSequence = 1)
        assertEquals(RegistrationError.NO_FREE_SEAT, failure(RegistrationEngine.approve(e, regs, "w1", organizer, NOW)))
    }

    @Test
    fun `decline removes the person from the waitlist without a seat`() {
        val regs = listOf(registration("w1", p2, RegistrationStatus.WAITLISTED, queue = 1))
        val e = event(capacity = 1, occupied = 1, waitlistCount = 1, waitlistSequence = 1)

        val result = success(RegistrationEngine.decline(e, regs, "w1", organizer, NOW))
        assertEquals(RegistrationStatus.DECLINED, result.registration.status)
        assertEquals(NOW, result.registration.declinedAt)
        assertEquals(1, result.event.occupiedCount)
        assertEquals(0, result.event.waitlistCount)
    }

    @Test
    fun `declined participants cannot rejoin the event`() {
        val regs = listOf(registration("w1", p2, RegistrationStatus.DECLINED, queue = 1))
        val e = event(capacity = 1, occupied = 1)
        assertEquals(RegistrationError.WAITLIST_DECLINED, failure(RegistrationEngine.joinWaitlist(e, p2, regs, NOW, "w2")))
    }

    @Test
    fun `only the event's organizer can approve or decline, and only waitlisted entries`() {
        val regs = listOf(
            registration("w1", p2, RegistrationStatus.WAITLISTED, queue = 1),
            registration("r1", p1, RegistrationStatus.REGISTERED),
        )
        val e = event(capacity = 3, occupied = 1, waitlistCount = 1)
        val otherOrganizer = organizer.copy(uid = "someone-else")

        assertEquals(RegistrationError.NOT_EVENT_ORGANIZER, failure(RegistrationEngine.approve(e, regs, "w1", otherOrganizer, NOW)))
        assertEquals(RegistrationError.NOT_EVENT_ORGANIZER, failure(RegistrationEngine.decline(e, regs, "w1", p1, NOW)))
        assertEquals(RegistrationError.NOT_WAITLISTED, failure(RegistrationEngine.approve(e, regs, "r1", organizer, NOW)))
        assertEquals(RegistrationError.REGISTRATION_NOT_FOUND, failure(RegistrationEngine.decline(e, regs, "nope", organizer, NOW)))
    }

    @Test
    fun `cannot cancel another participant's registration`() {
        val regs = listOf(registration("r1", p1, RegistrationStatus.REGISTERED))
        val result = RegistrationEngine.cancel(event(occupied = 1), regs, "r1", p2, NOW)
        assertEquals(RegistrationError.NOT_OWNER, (result as CancellationResult.Failure).error)
    }

    @Test
    fun `cancelled and attended registrations cannot be cancelled`() {
        val regs = listOf(
            registration("c", p1, RegistrationStatus.CANCELLED),
            registration("a", p2, RegistrationStatus.ATTENDED),
        )
        assertEquals(RegistrationError.NOT_ACTIVE, (RegistrationEngine.cancel(event(), regs, "c", p1, NOW) as CancellationResult.Failure).error)
        assertEquals(RegistrationError.NOT_ACTIVE, (RegistrationEngine.cancel(event(), regs, "a", p2, NOW) as CancellationResult.Failure).error)
    }

    @Test
    fun `leaving the waitlist is allowed after the cutoff and releases no seat`() {
        val regs = listOf(registration("w", p2, RegistrationStatus.WAITLISTED, queue = 1))
        val e = event(capacity = 1, occupied = 1, waitlistCount = 1, cutoff = NOW)
        val result = RegistrationEngine.cancel(e, regs, "w", p2, NOW) as CancellationResult.Success
        assertEquals(1, result.event.occupiedCount)
        assertEquals(0, result.event.waitlistCount)
    }

    @Test
    fun `seat occupancy follows registration status`() {
        assertTrue(RegistrationStatus.REGISTERED.occupiesSeat)
        assertTrue(RegistrationStatus.ATTENDED.occupiesSeat)
        assertFalse(RegistrationStatus.WAITLISTED.occupiesSeat)
        assertFalse(RegistrationStatus.CANCELLED.occupiesSeat)
    }
}
