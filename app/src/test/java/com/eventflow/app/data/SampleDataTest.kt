package com.eventflow.app.data

import com.eventflow.app.TestData.NOW
import com.eventflow.app.data.local.SampleData
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.RegistrationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleDataTest {

    private val seed = SampleData.create(NOW)

    @Test
    fun `contains the five required sample events, all marked as sample data`() {
        assertEquals(
            setOf(
                "Barangay Livelihood Fair", "First Aid Seminar", "Community Clean-up Drive",
                "Youth Leadership Workshop", "Health Awareness Seminar",
            ),
            seed.events.map { it.title }.toSet(),
        )
        assertTrue(seed.events.all { it.isSample && it.eventId.startsWith("sample-") })
        assertTrue(seed.registrations.all { it.registrationId.startsWith("sample-") })
    }

    @Test
    fun `seat counters match the sample registrations`() {
        seed.events.forEach { event ->
            val regs = seed.registrations.filter { it.eventId == event.eventId }
            assertEquals(event.title, regs.count { it.status.occupiesSeat }, event.occupiedCount)
            assertEquals(event.title, regs.count { it.status == RegistrationStatus.WAITLISTED }, event.waitlistCount)
            assertTrue(event.title, event.occupiedCount <= event.capacity)
        }
    }

    @Test
    fun `sample events cover the demo scenarios`() {
        val byTitle = seed.events.associateBy { it.title }
        assertTrue(byTitle.getValue("First Aid Seminar").isFull)
        assertEquals(EventStatus.DRAFT, byTitle.getValue("Health Awareness Seminar").status)
        assertTrue(byTitle.getValue("Youth Leadership Workshop").registrationDeadline.isBefore(NOW))
        val cleanup = byTitle.getValue("Community Clean-up Drive")
        assertTrue(cleanup.cancellationCutoff.isBefore(NOW) && cleanup.registrationDeadline.isAfter(NOW))
    }
}
