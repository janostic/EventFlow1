package com.eventflow.app.ui.organizer

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.eventflow.app.R
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.databinding.ActivityParticipantListBinding
import com.eventflow.app.ui.common.collectWhenStarted
import com.eventflow.app.ui.common.requireSession
import com.eventflow.app.ui.common.text
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/**
 * Screen 6 — Participant List for one event, with status filters and search.
 * The organizer approves or declines waitlisted participants here.
 */
class ParticipantListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityParticipantListBinding
    private val viewModel: ParticipantListViewModel by viewModels { ParticipantListViewModel.Factory }
    private val adapter = ParticipantAdapter(
        onApprove = { viewModel.approve(it) },
        onDecline = { confirmDecline(it) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireSession(Role.ORGANIZER) ?: return

        binding = ActivityParticipantListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.participantList.adapter = adapter
        binding.searchInput.doAfterTextChanged { viewModel.onQueryChanged(it?.toString().orEmpty()) }
        binding.statusFilterGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            viewModel.onFilterChanged(
                when (checkedIds.firstOrNull()) {
                    R.id.chipStatusRegistered -> StatusFilter.REGISTERED
                    R.id.chipStatusWaitlisted -> StatusFilter.WAITLISTED
                    R.id.chipStatusDeclined -> StatusFilter.DECLINED
                    R.id.chipStatusCancelled -> StatusFilter.CANCELLED
                    R.id.chipStatusAttended -> StatusFilter.ATTENDED
                    else -> StatusFilter.ALL
                }
            )
        }

        collectWhenStarted(viewModel.uiState, ::render)
        collectWhenStarted(viewModel.events) { event ->
            when (event) {
                is ParticipantListViewModel.ListEvent.ShowMessage ->
                    Snackbar.make(binding.root, text(event.message), Snackbar.LENGTH_LONG).show()
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    private fun confirmDecline(item: ParticipantItem) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.decline_confirm_title, item.registration.participantName))
            .setMessage(R.string.decline_confirm_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_decline) { _, _ -> viewModel.decline(item) }
            .show()
    }

    private fun render(state: ParticipantListViewModel.UiState) {
        binding.progress.isVisible = state.isLoading

        val error = state.error
        if (error != null) {
            binding.controls.isVisible = false
            binding.participantList.isVisible = false
            binding.emptyState.root.isVisible = true
            binding.emptyState.emptyTitle.setText(error)
            binding.emptyState.emptyMessage.text = ""
            return
        }
        if (state.isLoading) return

        supportActionBar?.subtitle = state.eventTitle
        binding.controls.isVisible = true
        binding.participantList.isVisible = true

        fun count(status: RegistrationStatus) = state.counts[status] ?: 0
        binding.summaryText.text = getString(
            R.string.participant_summary,
            state.seatsTaken,
            state.capacity,
            state.freeSeats,
            state.waitlisted,
        )
        // Explain why Approve is greyed out: people are waiting but no seat is free.
        binding.waitlistHint.isVisible = state.waitlisted > 0 && state.freeSeats == 0
        binding.chipStatusAll.text = getString(R.string.filter_status_all, state.total)
        binding.chipStatusRegistered.text =
            getString(R.string.filter_status_registered, count(RegistrationStatus.REGISTERED))
        binding.chipStatusWaitlisted.text =
            getString(R.string.filter_status_waitlisted, count(RegistrationStatus.WAITLISTED))
        binding.chipStatusDeclined.text =
            getString(R.string.filter_status_declined, count(RegistrationStatus.DECLINED))
        binding.chipStatusCancelled.text =
            getString(R.string.filter_status_cancelled, count(RegistrationStatus.CANCELLED))
        binding.chipStatusAttended.text =
            getString(R.string.filter_status_attended, count(RegistrationStatus.ATTENDED))

        adapter.submitList(state.items)
        val isEmpty = state.items.isEmpty()
        binding.emptyState.root.isVisible = isEmpty
        if (isEmpty) {
            binding.emptyState.emptyTitle.setText(
                if (state.isFiltered) R.string.empty_participants_filtered_title else R.string.empty_participants_title
            )
            binding.emptyState.emptyMessage.setText(
                if (state.isFiltered) R.string.empty_participants_filtered_message else R.string.empty_participants_message
            )
        }
    }
}
