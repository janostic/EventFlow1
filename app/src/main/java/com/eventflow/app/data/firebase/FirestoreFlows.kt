package com.eventflow.app.data.firebase

import android.util.Log
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

private const val TAG = "EventFlowFirestore"

/**
 * Live results of [this] query. A listener error (usually the security rules
 * refusing the read, e.g. right after logout) emits [onError] instead of
 * crashing the screen that collects the flow.
 */
internal fun <T> Query.observe(onError: T, transform: (List<DocumentSnapshot>) -> T): Flow<T> = callbackFlow {
    val registration = addSnapshotListener { snapshot, error ->
        when {
            error != null -> {
                Log.w(TAG, "Query listener failed", error)
                trySend(onError)
            }
            snapshot != null -> trySend(transform(snapshot.documents))
        }
    }
    awaitClose { registration.remove() }
}.conflate()

/** Live value of one document; emits null when it is missing or unreadable. */
internal fun <T : Any> DocumentReference.observe(transform: (DocumentSnapshot) -> T): Flow<T?> = callbackFlow {
    val registration = addSnapshotListener { snapshot, error ->
        when {
            error != null -> {
                Log.w(TAG, "Document listener failed: $path", error)
                trySend(null)
            }
            snapshot == null || !snapshot.exists() -> trySend(null)
            else -> trySend(runCatching { transform(snapshot) }.getOrNull())
        }
    }
    awaitClose { registration.remove() }
}.conflate()
