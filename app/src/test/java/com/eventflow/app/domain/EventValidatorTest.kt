package com.eventflow.app.domain

import com.eventflow.app.TestData.NOW
import com.eventflow.app.domain.validation.EventField
import com.eventflow.app.domain.validation.EventInput
import com.eventflow.app.domain.validation.EventValidationError
import com.eventflow.app.domain.validation.EventValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class EventValidatorTest {

    private val start = NOW.plus(Duration.ofDays(5))

    private fun valid() = EventInput(
        title = "First Aid Seminar",
        description = "Basic first aid.",
        venue = "Parish Center",
        startAt = start,
        endAt = start.plus(Duration.ofHours(3)),
        capacityText = "30",
        registrationDeadline = start.minus(Duration.ofHours(1)),
        cancellationCutoff = start.minus(Duration.ofHours(24)),
    )

    private fun validate(input: EventInput, requireFuture: Boolean = true, occupied: Int = 0) =
        EventValidator.validate(input, NOW, requireFuture, occupied)

    @Test
    fun `valid event has no errors`() {
        assertTrue(validate(valid()).isEmpty())
    }

    @Test
    fun `blank required text fields are rejected`() {
        val errors = validate(valid().copy(title = " ", description = "", venue = ""))
        assertEquals(EventValidationError.REQUIRED, errors[EventField.TITLE])
        assertEquals(EventValidationError.REQUIRED, errors[EventField.DESCRIPTION])
        assertEquals(EventValidationError.REQUIRED, errors[EventField.VENUE])
    }

    @Test
    fun `title longer than the limit is rejected`() {
        val errors = validate(valid().copy(title = "x".repeat(EventValidator.MAX_TITLE + 1)))
        assertEquals(EventValidationError.TOO_LONG, errors[EventField.TITLE])
    }

    @Test
    fun `missing dates are rejected`() {
        val errors = validate(valid().copy(startAt = null, endAt = null, registrationDeadline = null, cancellationCutoff = null))
        assertEquals(EventValidationError.REQUIRED, errors[EventField.START])
        assertEquals(EventValidationError.REQUIRED, errors[EventField.END])
        assertEquals(EventValidationError.REQUIRED, errors[EventField.DEADLINE])
        assertEquals(EventValidationError.REQUIRED, errors[EventField.CUTOFF])
    }

    @Test
    fun `end must be after start`() {
        assertEquals(EventValidationError.END_BEFORE_START, validate(valid().copy(endAt = start))[EventField.END])
    }

    @Test
    fun `start in the past is rejected for new events only`() {
        val past = valid().copy(
            startAt = NOW.minus(Duration.ofHours(1)),
            endAt = NOW.plus(Duration.ofHours(2)),
            registrationDeadline = NOW.minus(Duration.ofHours(2)),
            cancellationCutoff = NOW.minus(Duration.ofHours(25)),
        )
        assertEquals(EventValidationError.START_IN_PAST, validate(past)[EventField.START])
        assertTrue(validate(past, requireFuture = false).isEmpty())
    }

    @Test
    fun `capacity must be a positive whole number`() {
        listOf("", "0", "-5", "2.5", "abc").forEach { text ->
            assertEquals(
                "capacity '$text'",
                EventValidationError.CAPACITY_NOT_POSITIVE_INTEGER,
                validate(valid().copy(capacityText = text))[EventField.CAPACITY],
            )
        }
        assertEquals(EventValidationError.CAPACITY_TOO_LARGE, validate(valid().copy(capacityText = "10001"))[EventField.CAPACITY])
    }

    @Test
    fun `capacity cannot drop below seats already taken`() {
        val errors = validate(valid().copy(capacityText = "11"), occupied = 12)
        assertEquals(EventValidationError.CAPACITY_BELOW_OCCUPANCY, errors[EventField.CAPACITY])
        assertTrue(validate(valid().copy(capacityText = "12"), occupied = 12).isEmpty())
    }

    @Test
    fun `registration deadline must be before start and in the future`() {
        assertEquals(
            EventValidationError.DEADLINE_AFTER_START,
            validate(valid().copy(registrationDeadline = start.plus(Duration.ofMinutes(1))))[EventField.DEADLINE],
        )
        assertEquals(
            EventValidationError.DEADLINE_IN_PAST,
            validate(valid().copy(registrationDeadline = NOW))[EventField.DEADLINE],
        )
    }

    @Test
    fun `cancellation cutoff must not be after start`() {
        assertEquals(
            EventValidationError.CUTOFF_AFTER_START,
            validate(valid().copy(cancellationCutoff = start.plus(Duration.ofMinutes(1))))[EventField.CUTOFF],
        )
    }
}
