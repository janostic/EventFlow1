package com.eventflow.app.ui.common

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.eventflow.app.R
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.RegistrationStatus
import com.google.android.material.chip.Chip

/** Reusable status indicator for events. */
fun Chip.showEventStatus(status: EventStatus) = when (status) {
    EventStatus.DRAFT -> applyStatus(R.string.status_draft, R.color.chip_draft_bg, R.color.chip_draft_text)
    EventStatus.OPEN -> applyStatus(R.string.status_open, R.color.chip_open_bg, R.color.chip_open_text)
    EventStatus.CLOSED -> applyStatus(R.string.status_closed, R.color.chip_closed_bg, R.color.chip_closed_text)
    EventStatus.CANCELLED -> applyStatus(R.string.status_cancelled, R.color.chip_cancelled_bg, R.color.chip_cancelled_text)
}

/** Reusable status indicator for registrations. */
fun Chip.showRegistrationStatus(status: RegistrationStatus) = when (status) {
    RegistrationStatus.REGISTERED ->
        applyStatus(R.string.status_registered, R.color.chip_registered_bg, R.color.chip_registered_text)
    RegistrationStatus.WAITLISTED ->
        applyStatus(R.string.status_waitlisted, R.color.chip_closed_bg, R.color.chip_closed_text)
    RegistrationStatus.CANCELLED ->
        applyStatus(R.string.status_cancelled, R.color.chip_cancelled_bg, R.color.chip_cancelled_text)
    RegistrationStatus.ATTENDED ->
        applyStatus(R.string.status_attended, R.color.chip_attended_bg, R.color.chip_attended_text)
    RegistrationStatus.DECLINED ->
        applyStatus(R.string.status_declined, R.color.chip_cancelled_bg, R.color.chip_cancelled_text)
}

private fun Chip.applyStatus(@StringRes label: Int, @ColorRes background: Int, @ColorRes textColor: Int) {
    setText(label)
    chipBackgroundColor = ContextCompat.getColorStateList(context, background)
    setTextColor(ContextCompat.getColor(context, textColor))
}
