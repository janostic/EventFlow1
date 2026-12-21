package com.eventflow.app

import android.content.Context
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import com.eventflow.app.data.firebase.FirebaseAuthRepository
import com.eventflow.app.data.firebase.FirestoreEventRepository
import com.eventflow.app.data.firebase.FirestoreRegistrationRepository
import com.eventflow.app.data.local.LocalAuthRepository
import com.eventflow.app.data.local.LocalDataStore
import com.eventflow.app.data.local.LocalEventRepository
import com.eventflow.app.data.local.LocalRegistrationRepository
import com.eventflow.app.data.local.SampleData
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.EventRepository
import com.eventflow.app.data.repository.RegistrationRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.time.Instant

/**
 * Creates the app's shared objects once; screens depend only on the interfaces.
 *
 * Firebase mode is used when the app was built with `app/google-services.json`
 * (the google-services plugin then initialises Firebase at startup). Otherwise
 * the app runs on in-memory sample data, as in Phase 1.
 */
class AppContainer(
    context: Context,
    val clock: () -> Instant = { Instant.now() },
) {

    val usesFirebase: Boolean = FirebaseApp.getApps(context).isNotEmpty()

    val authRepository: AuthRepository
    val eventRepository: EventRepository
    val registrationRepository: RegistrationRepository

    init {
        if (usesFirebase) {
            val auth = FirebaseAuth.getInstance()
            val db = FirebaseFirestore.getInstance()
            authRepository = FirebaseAuthRepository(auth, db, clock)
            eventRepository = FirestoreEventRepository(db)
            registrationRepository = FirestoreRegistrationRepository(db, auth, clock)
        } else {
            val store = LocalDataStore(SampleData.create(clock()))
            authRepository = LocalAuthRepository(store, clock)
            eventRepository = LocalEventRepository(store)
            registrationRepository = LocalRegistrationRepository(store, clock)
        }
    }
}

/** Gives ViewModel factories access to the container. */
fun CreationExtras.appContainer(): AppContainer =
    (checkNotNull(this[APPLICATION_KEY]) as EventFlowApplication).container
