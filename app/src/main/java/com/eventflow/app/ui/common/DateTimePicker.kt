package com.eventflow.app.ui.common

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import com.eventflow.app.utils.DateTimeUtils
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.Instant

/**
 * Reusable date-then-time picker. The result is in Philippine time
 * (see [DateTimeUtils.ZONE]) and returned as an [Instant].
 */
fun AppCompatActivity.pickDateTime(@StringRes title: Int, initial: Instant?, onPicked: (Instant) -> Unit) {
    val base = initial ?: Instant.now()
    val datePicker = MaterialDatePicker.Builder.datePicker()
        .setTitleText(title)
        .setSelection(DateTimeUtils.toPickerDateMillis(base))
        .build()

    datePicker.addOnPositiveButtonClickListener { selectedDateMillis ->
        val timePicker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_12H)
            .setHour(if (initial != null) DateTimeUtils.hourOf(initial) else 9)
            .setMinute(if (initial != null) DateTimeUtils.minuteOf(initial) else 0)
            .setTitleText(title)
            .build()
        timePicker.addOnPositiveButtonClickListener {
            onPicked(DateTimeUtils.combine(selectedDateMillis, timePicker.hour, timePicker.minute))
        }
        timePicker.show(supportFragmentManager, "time_picker")
    }
    datePicker.show(supportFragmentManager, "date_picker")
}
