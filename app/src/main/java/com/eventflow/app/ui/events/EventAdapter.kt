package com.eventflow.app.ui.events

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.eventflow.app.R
import com.eventflow.app.data.model.Event
import com.eventflow.app.databinding.ItemEventBinding
import com.eventflow.app.ui.common.showRegistrationStatus
import com.eventflow.app.utils.DateTimeUtils
import com.google.android.material.color.MaterialColors

/** RecyclerView adapter for the participant event list. */
class EventAdapter(
    private val onEventClick: (Event) -> Unit,
) : ListAdapter<EventListItem, EventAdapter.EventViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder =
        EventViewHolder(ItemEventBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) = holder.bind(getItem(position))

    inner class EventViewHolder(private val binding: ItemEventBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: EventListItem) {
            val event = item.event
            val context = binding.root.context
            binding.eventTitle.text = event.title
            binding.eventDate.text = DateTimeUtils.formatRange(event.startAt, event.endAt)
            binding.eventVenue.text = event.venue

            when (item.seatState) {
                SeatState.AVAILABLE -> {
                    binding.seatsText.text = context.getString(R.string.seats_left, event.remainingSeats, event.capacity)
                    binding.seatsText.setTextColor(
                        MaterialColors.getColor(binding.seatsText, com.google.android.material.R.attr.colorSecondary)
                    )
                }
                SeatState.FULL -> {
                    binding.seatsText.setText(R.string.seats_full)
                    binding.seatsText.setTextColor(ContextCompat.getColor(context, R.color.chip_closed_text))
                }
                SeatState.CLOSED -> {
                    binding.seatsText.setText(R.string.seats_closed)
                    binding.seatsText.setTextColor(
                        MaterialColors.getColor(binding.seatsText, com.google.android.material.R.attr.colorOnSurfaceVariant)
                    )
                }
            }

            binding.sampleChip.isVisible = event.isSample
            val myStatus = item.myStatus
            binding.myStatusChip.isVisible = myStatus != null
            if (myStatus != null) binding.myStatusChip.showRegistrationStatus(myStatus)

            binding.root.contentDescription = "${event.title}, ${binding.eventDate.text}, ${binding.seatsText.text}"
            binding.root.setOnClickListener { onEventClick(event) }
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<EventListItem>() {
            override fun areItemsTheSame(oldItem: EventListItem, newItem: EventListItem) =
                oldItem.event.eventId == newItem.event.eventId

            override fun areContentsTheSame(oldItem: EventListItem, newItem: EventListItem) = oldItem == newItem
        }
    }
}
