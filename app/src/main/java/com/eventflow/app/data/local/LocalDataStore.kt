package com.eventflow.app.data.local

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

/**
 * Phase 1 in-memory database. Data resets when the app process ends.
 * [mutex] plays the role a Firestore transaction plays from Phase 2 on:
 * every read-check-write runs while holding it.
 */
class LocalDataStore(seed: SampleData.Seed) {
    val users = MutableStateFlow(seed.users.associateBy { it.email.lowercase() })
    val events = MutableStateFlow(seed.events.associateBy { it.eventId })
    val registrations = MutableStateFlow(seed.registrations)
    val mutex = Mutex()
}
