package com.eventflow.app.ui.events

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.eventflow.app.R
import com.eventflow.app.data.model.Role
import com.eventflow.app.databinding.ActivityEventListBinding
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.collectWhenStarted
import com.eventflow.app.ui.common.confirmLogout
import com.eventflow.app.ui.common.requireSession

/** Screen 2 — Event List (participant home) with search and filters. */
class EventListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventListBinding
    private val viewModel: EventListViewModel by viewModels { EventListViewModel.Factory }
    private val adapter = EventAdapter { event ->
        startActivity(AppNavigator.eventDetails(this, event.eventId))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = requireSession(Role.PARTICIPANT) ?: return

        binding = ActivityEventListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.title = getString(R.string.title_events)
        supportActionBar?.subtitle = getString(R.string.signed_in_as, user.fullName)

        binding.eventList.adapter = adapter
        binding.searchInput.doAfterTextChanged { viewModel.onQueryChanged(it?.toString().orEmpty()) }
        binding.filterGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            viewModel.onFilterChanged(
                when (checkedIds.firstOrNull()) {
                    R.id.chipAvailable -> EventFilter.AVAILABLE
                    R.id.chipThisWeek -> EventFilter.THIS_WEEK
                    else -> EventFilter.ALL
                }
            )
        }

        collectWhenStarted(viewModel.uiState, ::render)
    }

    private fun render(state: EventListViewModel.UiState) {
        binding.progress.isVisible = state.isLoading
        binding.sampleBanner.isVisible = state.hasSampleData
        adapter.submitList(state.items)

        val isEmpty = !state.isLoading && state.items.isEmpty()
        binding.emptyState.root.isVisible = isEmpty
        if (isEmpty) {
            binding.emptyState.emptyTitle.setText(
                if (state.isFiltered) R.string.empty_search_title else R.string.empty_events_title
            )
            binding.emptyState.emptyMessage.setText(
                if (state.isFiltered) R.string.empty_search_message else R.string.empty_events_message
            )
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
