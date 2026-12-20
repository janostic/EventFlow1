package com.eventflow.app.ui.organizer

import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.eventflow.app.R
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.databinding.ActivityEventFormBinding
import com.eventflow.app.domain.validation.EventField
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.collectWhenStarted
import com.eventflow.app.ui.common.messageRes
import com.eventflow.app.ui.common.pickDateTime
import com.eventflow.app.ui.common.requireSession
import com.eventflow.app.ui.common.text
import com.eventflow.app.utils.DateTimeUtils
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout

/** Screen 5 — Create / Edit Event with validation and date-time pickers. */
class EventFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventFormBinding
    private val viewModel: EventFormViewModel by viewModels { EventFormViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireSession(Role.ORGANIZER) ?: return

        binding = ActivityEventFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(
            if (intent.hasExtra(AppNavigator.EXTRA_EVENT_ID)) R.string.title_edit_event else R.string.title_create_event
        )

        binding.titleInput.doAfterTextChanged { viewModel.onTitleChanged(it?.toString().orEmpty()) }
        binding.descriptionInput.doAfterTextChanged { viewModel.onDescriptionChanged(it?.toString().orEmpty()) }
        binding.venueInput.doAfterTextChanged { viewModel.onVenueChanged(it?.toString().orEmpty()) }
        binding.capacityInput.doAfterTextChanged { viewModel.onCapacityChanged(it?.toString().orEmpty()) }

        binding.startInput.setOnClickListener {
            pickDateTime(R.string.pick_start, viewModel.state.value.startAt) { viewModel.onStartPicked(it) }
        }
        binding.endInput.setOnClickListener {
            val s = viewModel.state.value
            pickDateTime(R.string.pick_end, s.endAt ?: s.startAt) { viewModel.onEndPicked(it) }
        }
        binding.deadlineInput.setOnClickListener {
            val s = viewModel.state.value
            pickDateTime(R.string.pick_deadline, s.deadline ?: s.startAt) { viewModel.onDeadlinePicked(it) }
        }
        binding.cutoffInput.setOnClickListener {
            val s = viewModel.state.value
            pickDateTime(R.string.pick_cutoff, s.cutoff ?: s.startAt) { viewModel.onCutoffPicked(it) }
        }

        binding.draftButton.setOnClickListener { viewModel.save(publish = false) }
        binding.publishButton.setOnClickListener { viewModel.save(publish = true) }

        collectWhenStarted(viewModel.state, ::render)
        collectWhenStarted(viewModel.events) { event ->
            when (event) {
                is EventFormViewModel.FormEvent.Saved -> {
                    Toast.makeText(this, event.messageRes, Toast.LENGTH_LONG).show()
                    finish()
                }
                is EventFormViewModel.FormEvent.ShowMessage ->
                    Snackbar.make(binding.root, text(event.message), Snackbar.LENGTH_LONG).show()
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    private fun render(state: EventFormViewModel.FormState) {
        binding.progress.isVisible = state.isLoading

        val loadError = state.loadError
        if (loadError != null) {
            binding.formScroll.isVisible = false
            binding.buttonBar.isVisible = false
            binding.emptyState.root.isVisible = true
            binding.emptyState.emptyTitle.setText(loadError)
            binding.emptyState.emptyMessage.text = ""
            return
        }
        binding.formScroll.isVisible = !state.isLoading
        binding.buttonBar.isVisible = !state.isLoading

        val existing = state.existing
        if (existing != null && !viewModel.initialValuesApplied) {
            binding.titleInput.setText(existing.title)
            binding.descriptionInput.setText(existing.description)
            binding.venueInput.setText(existing.venue)
            binding.capacityInput.setText(existing.capacity.toString())
            viewModel.initialValuesApplied = true
        }

        binding.startInput.setText(state.startAt?.let(DateTimeUtils::formatDateTime).orEmpty())
        binding.endInput.setText(state.endAt?.let(DateTimeUtils::formatDateTime).orEmpty())
        binding.deadlineInput.setText(state.deadline?.let(DateTimeUtils::formatDateTime).orEmpty())
        binding.cutoffInput.setText(state.cutoff?.let(DateTimeUtils::formatDateTime).orEmpty())

        showError(binding.titleLayout, state, EventField.TITLE)
        showError(binding.descriptionLayout, state, EventField.DESCRIPTION)
        showError(binding.venueLayout, state, EventField.VENUE)
        showError(binding.capacityLayout, state, EventField.CAPACITY)
        showError(binding.startLayout, state, EventField.START)
        showError(binding.endLayout, state, EventField.END)
        showError(binding.deadlineLayout, state, EventField.DEADLINE)
        showError(binding.cutoffLayout, state, EventField.CUTOFF)

        val occupied = existing?.occupiedCount ?: 0
        binding.occupancyNote.isVisible = occupied > 0
        binding.occupancyNote.text = getString(R.string.occupancy_note, occupied)

        val isDraftOrNew = existing == null || existing.status == EventStatus.DRAFT
        binding.draftButton.isVisible = isDraftOrNew
        binding.publishButton.setText(if (isDraftOrNew) R.string.action_publish else R.string.action_save_changes)
        binding.draftButton.isEnabled = !state.isSaving
        binding.publishButton.isEnabled = !state.isSaving
    }

    private fun showError(layout: TextInputLayout, state: EventFormViewModel.FormState, field: EventField) {
        layout.error = state.errors[field]?.let { getString(it.messageRes()) }
    }
}
