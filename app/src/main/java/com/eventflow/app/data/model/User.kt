package com.eventflow.app.data.model

import java.time.Instant

enum class Role { PARTICIPANT, ORGANIZER, ADMIN }

/** An EventFlow account. Maps to `users/{uid}` in Firestore (Phase 2). */
data class User(
    val uid: String,
    val fullName: String,
    val email: String,
    val contactNumber: String = "",
    val role: Role = Role.PARTICIPANT,
    val isActive: Boolean = true,
    val createdAt: Instant,
)
