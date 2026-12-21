package com.eventflow.app.ui.organizer

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.eventflow.app.R
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.databinding.ItemParticipantBinding
import com.eventflow.app.ui.common.showRegistrationStatus
import com.eventflow.app.utils.DateTimeUtils

/**
 * RecyclerView adapter for an event's participant list. Waitlisted rows show
 * Approve (enabled only when a seat is free) and Decline.
 */
class ParticipantAdapter(
    private val onApprove: (ParticipantItem) -> Unit,
    private val onDecline: (ParticipantItem) -> Unit,
) : ListAdapter<ParticipantItem, ParticipantAdapter.ParticipantViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ParticipantViewHolder =
        ParticipantViewHolder(ItemParticipantBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ParticipantViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ParticipantViewHolder(private val binding: ItemParticipantBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ParticipantItem) {
            val registration = item.registration
            val context = binding.root.context
            binding.avatar.text = initials(registration.participantName)
            binding.participantName.text = registration.participantName
            binding.participantDetail.text = when (registration.status) {
                RegistrationStatus.REGISTERED -> {
                    val promotedAt = registration.promotedAt
                    if (promotedAt != null) {
                        context.getString(R.string.participant_detail_promoted, DateTimeUtils.formatShort(promotedAt))
                    } else {
                        context.getString(
                            R.string.participant_detail_registered,
                            DateTimeUtils.formatShort(registration.registeredAt),
                        )
                    }
                }
                RegistrationStatus.WAITLISTED -> context.getString(
                    R.string.participant_detail_waitlisted,
                    item.waitlistPosition ?: 0,
                    DateTimeUtils.formatShort(registration.registeredAt),
                )
                RegistrationStatus.CANCELLED -> context.getString(
                    R.string.participant_detail_cancelled,
                    DateTimeUtils.formatShort(registration.cancelledAt ?: registration.registeredAt),
                )
                RegistrationStatus.ATTENDED -> context.getString(
                    R.string.participant_detail_attended,
                    DateTimeUtils.formatShort(registration.attendedAt ?: registration.registeredAt),
                )
                RegistrationStatus.DECLINED -> context.getString(
                    R.string.participant_detail_declined,
                    DateTimeUtils.formatShort(registration.declinedAt ?: registration.registeredAt),
                )
            }
            binding.statusChip.showRegistrationStatus(registration.status)
            binding.root.contentDescription =
                "${registration.participantName}, ${binding.statusChip.text}, ${binding.participantDetail.text}"

            val waitlisted = registration.status == RegistrationStatus.WAITLISTED
            binding.decisionBar.isVisible = waitlisted
            binding.approveButton.isEnabled = waitlisted && item.canApprove && !item.isBusy
            binding.declineButton.isEnabled = waitlisted && !item.isBusy
            binding.approveButton.contentDescription =
                "${context.getString(R.string.action_approve)} ${registration.participantName}"
            binding.declineButton.contentDescription =
                "${context.getString(R.string.action_decline)} ${registration.participantName}"
            binding.approveButton.setOnClickListener { onApprove(item) }
            binding.declineButton.setOnClickListener { onDecline(item) }
        }

        private fun initials(name: String): String =
            name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<ParticipantItem>() {
            override fun areItemsTheSame(oldItem: ParticipantItem, newItem: ParticipantItem) =
                oldItem.registration.registrationId == newItem.registration.registrationId

            override fun areContentsTheSame(oldItem: ParticipantItem, newItem: ParticipantItem) = oldItem == newItem
        }
    }
}
