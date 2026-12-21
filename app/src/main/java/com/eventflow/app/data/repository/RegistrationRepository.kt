package com.eventflow.app.data.repository

import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.User
import com.eventflow.app.domain.registration.CancellationResult
import com.eventflow.app.domain.registration.RegistrationResult
import kotlinx.coroutines.flow.Flow

interface RegistrationRepository {
    fun observeEventRegistrations(eventId: String): Flow<List<Registration>>

    fun observeUserRegistrations(userId: String): Flow<List<Registration>>

    suspend fun register(eventId: String, user: User): RegistrationResult

    suspend fun joinWaitlist(eventId: String, user: User): RegistrationResult

    suspend fun cancel(eventId: String, registrationId: String, user: User): CancellationResult

    /** Organizer only: gives a free seat to a waitlisted participant. */
    suspend fun approve(eventId: String, registrationId: String, organizer: User): RegistrationResult

    /** Organizer only: removes a participant from the waitlist (status DECLINED). */
    suspend fun decline(eventId: String, registrationId: String, organizer: User): RegistrationResult
}
