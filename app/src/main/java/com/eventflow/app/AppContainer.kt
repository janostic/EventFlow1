package com.eventflow.app

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import com.eventflow.app.data.local.LocalAuthRepository
import com.eventflow.app.data.local.LocalDataStore
import com.eventflow.app.data.local.LocalEventRepository
import com.eventflow.app.data.local.LocalRegistrationRepository
import com.eventflow.app.data.local.SampleData
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.EventRepository
import com.eventflow.app.data.repository.RegistrationRepository
import java.time.Instant

/**
 * Creates the app's shared objects once. Phase 2 swaps the Local* classes for
 * Firestore implementations here; screens depend only on the interfaces.
 */
class AppContainer(val clock: () -> Instant = { Instant.now() }) {

    private val store = LocalDataStore(SampleData.create(clock()))

    val authRepository: AuthRepository = LocalAuthRepository(store, clock)
    val eventRepository: EventRepository = LocalEventRepository(store)
    val registrationRepository: RegistrationRepository = LocalRegistrationRepository(store, clock)
}

/** Gives ViewModel factories access to the container. */
fun CreationExtras.appContainer(): AppContainer =
    (checkNotNull(this[APPLICATION_KEY]) as EventFlowApplication).container
