package com.eventflow.app.data

import com.eventflow.app.TestData
import com.eventflow.app.TestData.NOW
import com.eventflow.app.data.local.LocalDataStore
import com.eventflow.app.data.local.LocalEventRepository
import com.eventflow.app.data.local.LocalRegistrationRepository
import com.eventflow.app.data.local.SampleData
import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.repository.SaveEventResult
import com.eventflow.app.domain.registration.CancellationResult
import com.eventflow.app.domain.registration.RegistrationError
import com.eventflow.app.domain.registration.RegistrationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalRepositoryTest {

    private fun storeWith(event: Event) =
        LocalDataStore(SampleData.Seed(users = emptyList(), events = listOf(event), registrations = emptyList()))

    @Test
    fun `simultaneous registrations for the last seat give it to exactly one participant`() = runBlocking {
        val store = storeWith(TestData.event(capacity = 1))
        val repo = LocalRegistrationRepository(store, { NOW }, latencyMs = 0)

        val results = (1..25).map { n ->
            async(Dispatchers.Default) { repo.register("e1", TestData.participant(n)) }
        }.awaitAll()

        assertEquals(1, results.count { it is RegistrationResult.Success })
        assertTrue(
            results.filterIsInstance<RegistrationResult.Failure>().all { it.error == RegistrationError.EVENT_FULL }
        )
        assertEquals(1, store.events.value.getValue("e1").occupiedCount)
        assertEquals(1, store.registrations.value.count { it.status == RegistrationStatus.REGISTERED })
    }

    @Test
    fun `a seat freed by cancellation goes to whoever the organizer approves`() = runBlocking {
        val store = storeWith(TestData.event(capacity = 1))
        val repo = LocalRegistrationRepository(store, { NOW }, latencyMs = 0)
        val first = TestData.participant(1)

        val registered = (repo.register("e1", first) as RegistrationResult.Success).registration
        val early = (repo.joinWaitlist("e1", TestData.participant(2)) as RegistrationResult.Success).registration
        val late = (repo.joinWaitlist("e1", TestData.participant(3)) as RegistrationResult.Success).registration

        // No free seat yet: approve is refused.
        assertEquals(
            RegistrationError.NO_FREE_SEAT,
            (repo.approve("e1", late.registrationId, TestData.organizer) as RegistrationResult.Failure).error,
        )

        assertTrue(repo.cancel("e1", registered.registrationId, first) is CancellationResult.Success)
        assertEquals(0, store.events.value.getValue("e1").occupiedCount) // seat stays free

        assertTrue(repo.approve("e1", late.registrationId, TestData.organizer) is RegistrationResult.Success)
        assertTrue(repo.decline("e1", early.registrationId, TestData.organizer) is RegistrationResult.Success)

        val byUser = store.registrations.value.associateBy { it.userId }
        assertEquals(RegistrationStatus.CANCELLED, byUser.getValue("p1").status)
        assertEquals(RegistrationStatus.DECLINED, byUser.getValue("p2").status)
        assertEquals(RegistrationStatus.REGISTERED, byUser.getValue("p3").status)
        assertEquals(3, store.registrations.value.size) // decisions update records, never add them
        val event = store.events.value.getValue("e1")
        assertEquals(1, event.occupiedCount)
        assertEquals(0, event.waitlistCount)
    }

    @Test
    fun `new events get an id and zero counters whatever the client sends`() = runBlocking {
        val store = storeWith(TestData.event())
        val repo = LocalEventRepository(store, latencyMs = 0)

        val draft = TestData.event().copy(eventId = "", occupiedCount = 99, waitlistCount = 5, isSample = true)
        val saved = (repo.saveEvent(draft) as SaveEventResult.Success).event

        assertTrue(saved.eventId.isNotBlank())
        assertEquals(0, saved.occupiedCount)
        assertEquals(0, saved.waitlistCount)
        assertEquals(false, saved.isSample)
    }

    @Test
    fun `edits cannot lower capacity below occupancy or change another organizer's event`() = runBlocking {
        val store = storeWith(TestData.event(capacity = 10, occupied = 6))
        val repo = LocalEventRepository(store, latencyMs = 0)
        val existing = store.events.value.getValue("e1")

        assertEquals(SaveEventResult.CapacityBelowOccupancy, repo.saveEvent(existing.copy(capacity = 5)))
        assertEquals(SaveEventResult.NotOwner, repo.saveEvent(existing.copy(organizerId = "someone-else")))
        assertTrue(repo.saveEvent(existing.copy(capacity = 6)) is SaveEventResult.Success)
    }

    @Test
    fun `raising capacity frees seats for approval without promoting anyone or letting newcomers in`() = runBlocking {
        val store = storeWith(TestData.event(capacity = 1))
        val registrations = LocalRegistrationRepository(store, { NOW }, latencyMs = 0)
        val events = LocalEventRepository(store, latencyMs = 0)

        registrations.register("e1", TestData.participant(1))
        registrations.joinWaitlist("e1", TestData.participant(2))

        val existing = store.events.value.getValue("e1")
        val saved = (events.saveEvent(existing.copy(capacity = 2)) as SaveEventResult.Success).event
        assertEquals(1, saved.occupiedCount)
        assertEquals(1, saved.waitlistCount)
        assertEquals(RegistrationStatus.WAITLISTED, store.registrations.value.single { it.userId == "p2" }.status)

        // The free seat is held for the waitlist: a newcomer cannot take it.
        assertEquals(
            RegistrationError.EVENT_FULL,
            (registrations.register("e1", TestData.participant(3)) as RegistrationResult.Failure).error,
        )
    }

    @Test
    fun `edits keep the stored seat counters`() = runBlocking {
        val store = storeWith(TestData.event(capacity = 10, occupied = 6, waitlistCount = 0))
        val repo = LocalEventRepository(store, latencyMs = 0)
        val existing = store.events.value.getValue("e1")

        val saved = (repo.saveEvent(existing.copy(title = "Renamed", occupiedCount = 0)) as SaveEventResult.Success).event
        assertEquals("Renamed", saved.title)
        assertEquals(6, saved.occupiedCount)
    }
}
