package com.eventflow.app.ui.events

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.eventflow.app.R
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.databinding.ActivityEventDetailsBinding
import com.eventflow.app.ui.common.collectWhenStarted
import com.eventflow.app.ui.common.requireSession
import com.eventflow.app.ui.common.showEventStatus
import com.eventflow.app.ui.common.showRegistrationStatus
import com.eventflow.app.ui.common.text
import com.eventflow.app.utils.DateTimeUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/** Screen 3 — Event Details with Register / Join waitlist / Cancel. */
class EventDetailsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventDetailsBinding
    private val viewModel: EventDetailsViewModel by viewModels { EventDetailsViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireSession(Role.PARTICIPANT) ?: return

        binding = ActivityEventDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.primaryAction.setOnClickListener { viewModel.onPrimaryAction() }
        binding.secondaryAction.setOnClickListener { confirmCancellation() }

        collectWhenStarted(viewModel.uiState, ::render)
        collectWhenStarted(viewModel.events) { event ->
            when (event) {
                is EventDetailsViewModel.DetailEvent.ShowMessage ->
                    Snackbar.make(binding.root, text(event.message), Snackbar.LENGTH_LONG).show()
                EventDetailsViewModel.DetailEvent.OfferWaitlist -> offerWaitlist()
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    private fun render(state: EventDetailsViewModel.UiState) {
        binding.progress.isVisible = state.isLoading

        if (state.notFound) {
            binding.contentScroll.isVisible = false
            binding.actionBar.isVisible = false
            binding.emptyState.root.isVisible = true
            binding.emptyState.emptyTitle.setText(R.string.empty_event_not_found_title)
            binding.emptyState.emptyMessage.setText(R.string.empty_event_not_found_message)
            return
        }
        val event = state.event ?: return

        binding.emptyState.root.isVisible = false
        binding.contentScroll.isVisible = true
        binding.detailTitle.text = event.title
        binding.statusChip.showEventStatus(event.status)
        binding.sampleChip.isVisible = event.isSample
        binding.detailDate.text = DateTimeUtils.formatRange(event.startAt, event.endAt)
        binding.detailVenue.text = event.venue
        binding.detailDeadline.text =
            getString(R.string.detail_deadline, DateTimeUtils.formatDateTime(event.registrationDeadline))
        binding.detailCutoff.text =
            getString(R.string.detail_cutoff, DateTimeUtils.formatDateTime(event.cancellationCutoff))
        binding.detailDescription.text = event.description

        binding.seatsValue.text = getString(R.string.slots_left_value, event.remainingSeats, event.capacity)
        val percent = if (event.capacity > 0) event.occupiedCount * 100 / event.capacity else 0
        binding.seatsBar.setProgressCompat(percent.coerceIn(0, 100), false)
        binding.waitlistInfo.isVisible = event.waitlistCount > 0
        binding.waitlistInfo.text = getString(R.string.waitlist_count, event.waitlistCount)

        val mine = state.myRegistration
        binding.myRegistrationCard.isVisible = mine != null
        if (mine != null) {
            binding.myStatusChip.showRegistrationStatus(mine.status)
            binding.myRegistrationDetail.text = when (mine.status) {
                RegistrationStatus.REGISTERED -> getString(
                    R.string.my_registered_since,
                    DateTimeUtils.formatDateTime(mine.promotedAt ?: mine.registeredAt),
                )
                RegistrationStatus.WAITLISTED -> getString(R.string.my_waitlist_position)
                RegistrationStatus.ATTENDED -> getString(R.string.my_attended)
                RegistrationStatus.DECLINED -> getString(R.string.my_declined)
                RegistrationStatus.CANCELLED -> ""
            }
        }

        val primary = state.primaryAction
        val secondary = state.secondaryAction
        binding.actionBar.isVisible = primary != null || secondary != null || state.blockedReason != null
        binding.primaryAction.isVisible = primary != null
        binding.primaryAction.isEnabled = state.primaryEnabled
        if (primary != null) binding.primaryAction.setText(primary.labelRes())
        binding.secondaryAction.isVisible = secondary != null
        binding.secondaryAction.isEnabled = state.secondaryEnabled
        if (secondary != null) binding.secondaryAction.setText(secondary.labelRes())
        binding.actionHint.isVisible = state.blockedReason != null
        state.blockedReason?.let { binding.actionHint.setText(it) }
        binding.submitProgress.isVisible = state.isSubmitting
    }

    private fun confirmCancellation() {
        val leavingWaitlist = viewModel.uiState.value.secondaryAction == DetailAction.LEAVE_WAITLIST
        MaterialAlertDialogBuilder(this)
            .setTitle(if (leavingWaitlist) R.string.leave_waitlist_confirm_title else R.string.cancel_confirm_title)
            .setMessage(if (leavingWaitlist) R.string.leave_waitlist_confirm_message else R.string.cancel_confirm_message)
            .setNegativeButton(R.string.action_keep, null)
            .setPositiveButton(R.string.action_confirm_cancel) { _, _ -> viewModel.cancelMyRegistration() }
            .show()
    }

    private fun offerWaitlist() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.waitlist_offer_title)
            .setMessage(R.string.waitlist_offer_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_join_waitlist) { _, _ -> viewModel.joinWaitlist() }
            .show()
    }

    private fun DetailAction.labelRes(): Int = when (this) {
        DetailAction.REGISTER -> R.string.action_register
        DetailAction.JOIN_WAITLIST -> R.string.action_join_waitlist
        DetailAction.CANCEL_REGISTRATION -> R.string.action_cancel_registration
        DetailAction.LEAVE_WAITLIST -> R.string.action_leave_waitlist
    }
}
