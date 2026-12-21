package com.eventflow.app.utils

object ValidationUtils {

    const val MIN_PASSWORD_LENGTH = 6

    // Plain regex instead of android.util.Patterns so it also runs in JVM unit tests.
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

    const val MAX_NAME_LENGTH = 80

    /** Optional field: blank is fine; otherwise 7–15 digits, with spaces, dashes or a leading +. */
    fun isValidContactNumber(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return true
        if (!Regex("^\\+?[0-9 ()-]+$").matches(trimmed)) return false
        return trimmed.count { it.isDigit() } in 7..15
    }
}
