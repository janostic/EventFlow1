package com.eventflow.app.ui.common

import android.app.Activity
import android.content.Context
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eventflow.app.AppContainer
import com.eventflow.app.EventFlowApplication
import com.eventflow.app.R
import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import com.eventflow.app.navigation.AppNavigator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** A user-facing message held by a ViewModel without needing a Context. */
data class UiMessage(@StringRes val resId: Int, val args: List<Any> = emptyList())

fun Context.text(message: UiMessage): String = getString(message.resId, *message.args.toTypedArray())

val Activity.appContainer: AppContainer
    get() = (application as EventFlowApplication).container

/**
 * Screen guard: returns the signed-in user if they have [role]; otherwise sends
 * them to the login screen and returns null. Call it first in onCreate.
 * (Phase 1 guard only. Real authorization is enforced by Firestore rules later.)
 */
fun AppCompatActivity.requireSession(role: Role): User? {
    val user = appContainer.authRepository.currentUser.value
    if (user == null || user.role != role) {
        // Sign out a wrong-role user so Login does not route them straight back here.
        if (user != null) appContainer.authRepository.logout()
        startActivity(AppNavigator.login(this))
        finish()
        return null
    }
    return user
}

/** Collects [flow] only while the screen is visible, restarting after rotation. */
fun <T> AppCompatActivity.collectWhenStarted(flow: Flow<T>, action: (T) -> Unit) {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.collect { action(it) }
        }
    }
}

fun AppCompatActivity.confirmLogout() {
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.logout_confirm_title)
        .setMessage(R.string.logout_confirm_message)
        .setNegativeButton(R.string.action_cancel, null)
        .setPositiveButton(R.string.action_logout) { _, _ ->
            appContainer.authRepository.logout()
            startActivity(AppNavigator.login(this))
            finish()
        }
        .show()
}
