package com.eventflow.app.ui.organizer

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.eventflow.app.R
import com.eventflow.app.data.model.Role
import com.eventflow.app.databinding.ActivityOrganizerDashboardBinding
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.collectWhenStarted
import com.eventflow.app.ui.common.confirmLogout
import com.eventflow.app.ui.common.requireSession

/** Screen 4 — Organizer Dashboard: the organizer's own events and live totals. */
class OrganizerDashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOrganizerDashboardBinding
    private val viewModel: OrganizerDashboardViewModel by viewModels { OrganizerDashboardViewModel.Factory }
    private val adapter = OrganizerEventAdapter(
        onParticipants = { startActivity(AppNavigator.participantList(this, it.eventId)) },
        onEdit = { startActivity(AppNavigator.eventForm(this, it.eventId)) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = requireSession(Role.ORGANIZER) ?: return

        binding = ActivityOrganizerDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.title = getString(R.string.title_organizer_dashboard)
        supportActionBar?.subtitle = getString(R.string.signed_in_as, user.fullName)

        binding.statEvents.statLabel.setText(R.string.stat_events)
        binding.statSeats.statLabel.setText(R.string.stat_seats_taken)
        binding.statWaitlisted.statLabel.setText(R.string.stat_waitlisted)

        binding.organizerEventList.adapter = adapter
        binding.createEventFab.setOnClickListener { startActivity(AppNavigator.eventForm(this, null)) }

        collectWhenStarted(viewModel.uiState, ::render)
    }

    private fun render(state: OrganizerDashboardViewModel.UiState) {
        binding.progress.isVisible = state.isLoading
        binding.sampleBanner.isVisible = state.hasSampleData
        binding.statEvents.statValue.text = state.totalEvents.toString()
        binding.statSeats.statValue.text = state.seatsTaken.toString()
        binding.statWaitlisted.statValue.text = state.waitlisted.toString()
        adapter.submitList(state.events)

        val isEmpty = !state.isLoading && state.events.isEmpty()
        binding.emptyState.root.isVisible = isEmpty
        if (isEmpty) {
            binding.emptyState.emptyTitle.setText(R.string.empty_organizer_title)
            binding.emptyState.emptyMessage.setText(R.string.empty_organizer_message)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (item.itemId == R.id.action_logout) {
            confirmLogout()
            true
        } else {
            super.onOptionsItemSelected(item)
        }
}
