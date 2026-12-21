package com.eventflow.app.ui.common

import androidx.annotation.StringRes
import com.eventflow.app.R
import com.eventflow.app.domain.registration.RegistrationError
import com.eventflow.app.domain.validation.EventValidationError

@StringRes
fun RegistrationError.messageRes(): Int = when (this) {
    RegistrationError.ACCOUNT_INACTIVE -> R.string.error_account_inactive_short
    RegistrationError.ROLE_NOT_ALLOWED -> R.string.error_role_not_allowed
    RegistrationError.EVENT_NOT_FOUND -> R.string.error_event_not_found
    RegistrationError.EVENT_NOT_OPEN -> R.string.error_event_not_open
    RegistrationError.EVENT_CANCELLED -> R.string.error_event_cancelled
    RegistrationError.EVENT_STARTED -> R.string.error_event_started
    RegistrationError.DEADLINE_PASSED -> R.string.error_deadline_passed
    RegistrationError.ALREADY_REGISTERED -> R.string.error_already_registered
    RegistrationError.ALREADY_WAITLISTED -> R.string.error_already_waitlisted
    RegistrationError.EVENT_FULL -> R.string.error_event_full
    RegistrationError.SEATS_AVAILABLE -> R.string.error_seats_available
    RegistrationError.REGISTRATION_NOT_FOUND -> R.string.error_registration_not_found
    RegistrationError.NOT_OWNER -> R.string.error_not_owner
    RegistrationError.NOT_ACTIVE -> R.string.error_not_active
    RegistrationError.CANCELLATION_CUTOFF_PASSED -> R.string.error_cutoff_passed
    RegistrationError.WAITLIST_DECLINED -> R.string.error_waitlist_declined
    RegistrationError.NOT_EVENT_ORGANIZER -> R.string.error_not_event_owner
    RegistrationError.NOT_WAITLISTED -> R.string.error_not_waitlisted
    RegistrationError.NO_FREE_SEAT -> R.string.error_no_free_seat
    RegistrationError.NETWORK_ERROR -> R.string.error_network
    RegistrationError.PERMISSION_DENIED -> R.string.error_permission_denied
}

@StringRes
fun EventValidationError.messageRes(): Int = when (this) {
    EventValidationError.REQUIRED -> R.string.error_field_required
    EventValidationError.TOO_LONG -> R.string.error_too_long
    EventValidationError.START_IN_PAST -> R.string.error_start_in_past
    EventValidationError.END_BEFORE_START -> R.string.error_end_before_start
    EventValidationError.CAPACITY_NOT_POSITIVE_INTEGER -> R.string.error_capacity_invalid
    EventValidationError.CAPACITY_TOO_LARGE -> R.string.error_capacity_too_large
    EventValidationError.CAPACITY_BELOW_OCCUPANCY -> R.string.error_capacity_below_occupancy
    EventValidationError.DEADLINE_AFTER_START -> R.string.error_deadline_after_start
    EventValidationError.DEADLINE_IN_PAST -> R.string.error_deadline_in_past
    EventValidationError.CUTOFF_AFTER_START -> R.string.error_cutoff_after_start
}
