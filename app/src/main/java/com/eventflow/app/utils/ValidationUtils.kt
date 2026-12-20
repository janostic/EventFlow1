package com.eventflow.app.utils

object ValidationUtils {

    const val MIN_PASSWORD_LENGTH = 6

    // Plain regex instead of android.util.Patterns so it also runs in JVM unit tests.
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())
}
