package com.eventflow.app.domain.validation

import java.time.Instant

/** Raw values from the Create/Edit Event form. */
data class EventInput(
    val title: String,
    val description: String,
    val venue: String,
    val startAt: Instant?,
    val endAt: Instant?,
    val capacityText: String,
    val registrationDeadline: Instant?,
    val cancellationCutoff: Instant?,
)

enum class EventField { TITLE, DESCRIPTION, VENUE, START, END, CAPACITY, DEADLINE, CUTOFF }

enum class EventValidationError {
    REQUIRED,
    TOO_LONG,
    START_IN_PAST,
    END_BEFORE_START,
    CAPACITY_NOT_POSITIVE_INTEGER,
    CAPACITY_TOO_LARGE,
    CAPACITY_BELOW_OCCUPANCY,
    DEADLINE_AFTER_START,
    DEADLINE_IN_PAST,
    CUTOFF_AFTER_START,
}

/** Event form rules (proposal BR-07, BR-10; master prompt BR-21). Pure Kotlin, unit tested. */
object EventValidator {

    const val MAX_TITLE = 100
    const val MAX_DESCRIPTION = 2000
    const val MAX_VENUE = 150
    const val MAX_CAPACITY = 10_000

    /**
     * @param requireFutureDates true when creating or publishing; false when editing
     *   an already published event (its deadline may legitimately be in the past).
     * @param occupiedCount seats already taken; capacity may not drop below it.
     * @return one error per invalid field; empty when the input is valid.
     */
    fun validate(
        input: EventInput,
        now: Instant,
        requireFutureDates: Boolean,
        occupiedCount: Int = 0,
    ): Map<EventField, EventValidationError> {
        val errors = linkedMapOf<EventField, EventValidationError>()

        checkText(input.title, MAX_TITLE)?.let { errors[EventField.TITLE] = it }
        checkText(input.description, MAX_DESCRIPTION)?.let { errors[EventField.DESCRIPTION] = it }
        checkText(input.venue, MAX_VENUE)?.let { errors[EventField.VENUE] = it }

        val start = input.startAt
        when {
            start == null -> errors[EventField.START] = EventValidationError.REQUIRED
            requireFutureDates && !start.isAfter(now) -> errors[EventField.START] = EventValidationError.START_IN_PAST
        }

        val end = input.endAt
        when {
            end == null -> errors[EventField.END] = EventValidationError.REQUIRED
            start != null && !end.isAfter(start) -> errors[EventField.END] = EventValidationError.END_BEFORE_START
        }

        val capacity = input.capacityText.trim().toIntOrNull()
        when {
            capacity == null || capacity < 1 ->
                errors[EventField.CAPACITY] = EventValidationError.CAPACITY_NOT_POSITIVE_INTEGER
            capacity > MAX_CAPACITY -> errors[EventField.CAPACITY] = EventValidationError.CAPACITY_TOO_LARGE
            capacity < occupiedCount -> errors[EventField.CAPACITY] = EventValidationError.CAPACITY_BELOW_OCCUPANCY
        }

        val deadline = input.registrationDeadline
        when {
            deadline == null -> errors[EventField.DEADLINE] = EventValidationError.REQUIRED
            start != null && deadline.isAfter(start) -> errors[EventField.DEADLINE] = EventValidationError.DEADLINE_AFTER_START
            requireFutureDates && !deadline.isAfter(now) -> errors[EventField.DEADLINE] = EventValidationError.DEADLINE_IN_PAST
        }

        val cutoff = input.cancellationCutoff
        when {
            cutoff == null -> errors[EventField.CUTOFF] = EventValidationError.REQUIRED
            start != null && cutoff.isAfter(start) -> errors[EventField.CUTOFF] = EventValidationError.CUTOFF_AFTER_START
        }

        return errors
    }

    private fun checkText(value: String, max: Int): EventValidationError? = when {
        value.isBlank() -> EventValidationError.REQUIRED
        value.trim().length > max -> EventValidationError.TOO_LONG
        else -> null
    }
}
