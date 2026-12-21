package com.eventflow.app.ui.organizer

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.eventflow.app.R
import com.eventflow.app.appContainer
import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.EventRepository
import com.eventflow.app.data.repository.SaveEventResult
import com.eventflow.app.domain.validation.EventField
import com.eventflow.app.domain.validation.EventInput
import com.eventflow.app.domain.validation.EventValidationError
import com.eventflow.app.domain.validation.EventValidator
import com.eventflow.app.navigation.AppNavigator
import com.eventflow.app.ui.common.UiMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

class EventFormViewModel(
    savedStateHandle: SavedStateHandle,
    private val eventRepository: EventRepository,
    authRepository: AuthRepository,
    private val clock: () -> Instant,
) : ViewModel() {

    data class FormState(
        val isLoading: Boolean = false,
        @StringRes val loadError: Int? = null,
        /** The event being edited, or null when creating a new one. */
        val existing: Event? = null,
        val startAt: Instant? = null,
        val endAt: Instant? = null,
        val deadline: Instant? = null,
        val cutoff: Instant? = null,
        val errors: Map<EventField, EventValidationError> = emptyMap(),
        val isSaving: Boolean = false,
    )

    sealed interface FormEvent {
        data class ShowMessage(val message: UiMessage) : FormEvent
        data class Saved(@StringRes val messageRes: Int) : FormEvent
    }

    private val eventId: String? = savedStateHandle.get<String>(AppNavigator.EXTRA_EVENT_ID)
    private val user: User = requireNotNull(authRepository.currentUser.value) { "No signed-in user" }

    private val _state = MutableStateFlow(FormState(isLoading = eventId != null))
    val state: StateFlow<FormState> = _state.asStateFlow()

    private val _events = Channel<FormEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Set by the screen after it has copied an existing event into the text fields. */
    var initialValuesApplied = false

    // Text fields are kept here (not in FormState) to avoid re-rendering on every key press.
    private var title = ""
    private var description = ""
    private var venue = ""
    private var capacityText = ""

    init {
        if (eventId != null) load(eventId)
    }

    private fun load(id: String) {
        viewModelScope.launch {
            val event = eventRepository.observeEvent(id).first()
            _state.value = when {
                event == null -> FormState(loadError = R.string.error_event_not_found)
                event.organizerId != user.uid -> FormState(loadError = R.string.error_not_event_owner)
                event.status == EventStatus.CANCELLED -> FormState(loadError = R.string.error_event_not_editable)
                else -> {
                    title = event.title
                    description = event.description
                    venue = event.venue
                    capacityText = event.capacity.toString()
                    FormState(
                        existing = event,
                        startAt = event.startAt,
                        endAt = event.endAt,
                        deadline = event.registrationDeadline,
                        cutoff = event.cancellationCutoff,
                    )
                }
            }
        }
    }

    fun onTitleChanged(value: String) { title = value; clearError(EventField.TITLE) }
    fun onDescriptionChanged(value: String) { description = value; clearError(EventField.DESCRIPTION) }
    fun onVenueChanged(value: String) { venue = value; clearError(EventField.VENUE) }
    fun onCapacityChanged(value: String) { capacityText = value; clearError(EventField.CAPACITY) }

    /** Also fills sensible defaults: 2-hour event, deadline 1 hour before, cutoff 24 hours before. */
    fun onStartPicked(value: Instant) = _state.update { s ->
        s.copy(
            startAt = value,
            endAt = s.endAt?.takeIf { it.isAfter(value) } ?: value.plus(Duration.ofHours(2)),
            deadline = s.deadline ?: value.minus(Duration.ofHours(1)),
            cutoff = s.cutoff ?: value.minus(Duration.ofHours(24)),
            // All four schedule fields now hold a value; earlier errors on them are stale.
            errors = s.errors - EventField.START - EventField.END - EventField.DEADLINE - EventField.CUTOFF,
        )
    }

    fun onEndPicked(value: Instant) = _state.update { it.copy(endAt = value, errors = it.errors - EventField.END) }

    fun onDeadlinePicked(value: Instant) =
        _state.update { it.copy(deadline = value, errors = it.errors - EventField.DEADLINE) }

    fun onCutoffPicked(value: Instant) =
        _state.update { it.copy(cutoff = value, errors = it.errors - EventField.CUTOFF) }

    /**
     * @param publish true for "Publish" (a new or draft event becomes OPEN);
     *   for an already published event this simply saves the changes.
     */
    fun save(publish: Boolean) {
        val s = _state.value
        if (s.isSaving || s.isLoading || s.loadError != null) return

        val existing = s.existing
        val now = clock()
        val publishing = publish && (existing == null || existing.status == EventStatus.DRAFT)
        val errors = EventValidator.validate(
            input = EventInput(title, description, venue, s.startAt, s.endAt, capacityText, s.deadline, s.cutoff),
            now = now,
            requireFutureDates = existing == null || publishing,
            occupiedCount = existing?.occupiedCount ?: 0,
        )
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            send(FormEvent.ShowMessage(UiMessage(R.string.msg_fix_errors)))
            return
        }

        val event = buildEvent(existing, publishing, now, s)
        val successMessage = when {
            publishing -> R.string.msg_event_published
            event.status == EventStatus.DRAFT -> R.string.msg_draft_saved
            else -> R.string.msg_event_updated
        }

        _state.update { it.copy(isSaving = true, errors = emptyMap()) }
        viewModelScope.launch {
            val result = eventRepository.saveEvent(event)
            _state.update { it.copy(isSaving = false) }
            when (result) {
                is SaveEventResult.Success -> _events.send(FormEvent.Saved(successMessage))
                SaveEventResult.CapacityBelowOccupancy -> {
                    _state.update {
                        it.copy(errors = it.errors + (EventField.CAPACITY to EventValidationError.CAPACITY_BELOW_OCCUPANCY))
                    }
                    _events.send(FormEvent.ShowMessage(UiMessage(R.string.msg_fix_errors)))
                }
                SaveEventResult.NotOwner -> _events.send(FormEvent.ShowMessage(UiMessage(R.string.error_not_event_owner)))
                SaveEventResult.NotEditable ->
                    _events.send(FormEvent.ShowMessage(UiMessage(R.string.error_event_not_editable)))
                SaveEventResult.NotFound -> _events.send(FormEvent.ShowMessage(UiMessage(R.string.error_event_not_found)))
                SaveEventResult.NetworkError -> _events.send(FormEvent.ShowMessage(UiMessage(R.string.error_network)))
                SaveEventResult.PermissionDenied ->
                    _events.send(FormEvent.ShowMessage(UiMessage(R.string.error_permission_denied)))
            }
        }
    }

    private fun buildEvent(existing: Event?, publishing: Boolean, now: Instant, s: FormState): Event {
        val start = checkNotNull(s.startAt)
        val end = checkNotNull(s.endAt)
        val deadline = checkNotNull(s.deadline)
        val cutoff = checkNotNull(s.cutoff)
        val capacity = capacityText.trim().toInt()

        return if (existing == null) {
            Event(
                eventId = "", // assigned by the repository
                title = title.trim(),
                description = description.trim(),
                venue = venue.trim(),
                startAt = start,
                endAt = end,
                capacity = capacity,
                registrationDeadline = deadline,
                cancellationCutoff = cutoff,
                status = if (publishing) EventStatus.OPEN else EventStatus.DRAFT,
                organizerId = user.uid,
                createdAt = now,
                updatedAt = now,
                publishedAt = if (publishing) now else null,
            )
        } else {
            existing.copy(
                title = title.trim(),
                description = description.trim(),
                venue = venue.trim(),
                startAt = start,
                endAt = end,
                capacity = capacity,
                registrationDeadline = deadline,
                cancellationCutoff = cutoff,
                status = if (publishing) EventStatus.OPEN else existing.status,
                updatedAt = now,
                publishedAt = if (publishing) now else existing.publishedAt,
            )
        }
    }

    private fun clearError(field: EventField) {
        if (field in _state.value.errors) _state.update { it.copy(errors = it.errors - field) }
    }

    private fun send(event: FormEvent) {
        viewModelScope.launch { _events.send(event) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = appContainer()
                EventFormViewModel(createSavedStateHandle(), c.eventRepository, c.authRepository, c.clock)
            }
        }
    }
}
