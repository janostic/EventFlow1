package com.eventflow.app.ui.organizer

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.eventflow.app.R
import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.databinding.ItemOrganizerEventBinding
import com.eventflow.app.ui.common.showEventStatus
import com.eventflow.app.utils.DateTimeUtils

/** RecyclerView adapter for the organizer's own events. */
class OrganizerEventAdapter(
    private val onParticipants: (Event) -> Unit,
    private val onEdit: (Event) -> Unit,
) : ListAdapter<Event, OrganizerEventAdapter.OrganizerEventViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrganizerEventViewHolder =
        OrganizerEventViewHolder(ItemOrganizerEventBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: OrganizerEventViewHolder, position: Int) = holder.bind(getItem(position))

    inner class OrganizerEventViewHolder(
        private val binding: ItemOrganizerEventBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(event: Event) {
            val context = binding.root.context
            binding.eventTitle.text = event.title
            binding.statusChip.showEventStatus(event.status)
            binding.eventDate.text = DateTimeUtils.formatRange(event.startAt, event.endAt)
            binding.occupancyText.text = context.getString(
                R.string.organizer_occupancy, event.occupiedCount, event.capacity, event.waitlistCount,
            )
            val percent = if (event.capacity > 0) event.occupiedCount * 100 / event.capacity else 0
            binding.occupancyBar.setProgressCompat(percent.coerceIn(0, 100), false)

            binding.editButton.isEnabled = event.status != EventStatus.CANCELLED
            binding.editButton.contentDescription = "${context.getString(R.string.action_edit)} ${event.title}"
            binding.participantsButton.contentDescription =
                "${context.getString(R.string.action_participants)} ${event.title}"
            binding.editButton.setOnClickListener { onEdit(event) }
            binding.participantsButton.setOnClickListener { onParticipants(event) }
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<Event>() {
            override fun areItemsTheSame(oldItem: Event, newItem: Event) = oldItem.eventId == newItem.eventId
            override fun areContentsTheSame(oldItem: Event, newItem: Event) = oldItem == newItem
        }
    }
}
