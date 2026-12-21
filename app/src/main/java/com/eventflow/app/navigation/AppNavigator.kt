package com.eventflow.app.navigation

import android.content.Context
import android.content.Intent
import com.eventflow.app.data.model.Role
import com.eventflow.app.ui.auth.LoginActivity
import com.eventflow.app.ui.auth.RegisterActivity
import com.eventflow.app.ui.events.EventDetailsActivity
import com.eventflow.app.ui.events.EventListActivity
import com.eventflow.app.ui.organizer.EventFormActivity
import com.eventflow.app.ui.organizer.OrganizerDashboardActivity
import com.eventflow.app.ui.organizer.ParticipantListActivity

/**
 * Every screen-to-screen navigation in one place. Data is passed between
 * screens as the event ID in an Intent extra; each screen loads the rest itself.
 */
object AppNavigator {

    /** Intent extra key. ViewModels read it from their SavedStateHandle. */
    const val EXTRA_EVENT_ID = "eventId"

    fun home(context: Context, role: Role): Intent = when (role) {
        Role.ORGANIZER -> Intent(context, OrganizerDashboardActivity::class.java)
        // Phase 1 has no admin screens; admins arrive in Phase 3.
        Role.PARTICIPANT, Role.ADMIN -> Intent(context, EventListActivity::class.java)
    }

    fun login(context: Context): Intent =
        Intent(context, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    fun register(context: Context): Intent = Intent(context, RegisterActivity::class.java)

    fun eventDetails(context: Context, eventId: String): Intent =
        Intent(context, EventDetailsActivity::class.java).putExtra(EXTRA_EVENT_ID, eventId)

    /** Pass null to create a new event. */
    fun eventForm(context: Context, eventId: String?): Intent =
        Intent(context, EventFormActivity::class.java).apply {
            if (eventId != null) putExtra(EXTRA_EVENT_ID, eventId)
        }

    fun participantList(context: Context, eventId: String): Intent =
        Intent(context, ParticipantListActivity::class.java).putExtra(EXTRA_EVENT_ID, eventId)
}
