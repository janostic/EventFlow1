package com.eventflow.app.data.local

import com.eventflow.app.data.model.Event
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.Registration
import com.eventflow.app.data.model.RegistrationStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import com.eventflow.app.utils.DateTimeUtils
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Phase 1 sample data. Every ID starts with "sample-" and every event has
 * isSample = true, so these records can never be confused with Firestore data.
 * Dates are relative to the moment the app starts, so the demo always works.
 */
object SampleData {

    const val ORGANIZER_EMAIL = "organizer@eventflow.local"
    const val PARTICIPANT_EMAIL = "juan@eventflow.local"

    data class Seed(
        val users: List<User>,
        val events: List<Event>,
        val registrations: List<Registration>,
    )

    private val participantNames = listOf(
        "Juan Dela Cruz", "Ana Reyes", "Jose Garcia", "Liza Mendoza", "Mark Villanueva",
        "Grace Bautista", "Paolo Ramos", "Kristine Aquino", "Miguel Torres", "Andrea Castillo",
        "Rafael Navarro", "Camille Flores", "Daniel Santos", "Patricia Lim",
    )

    fun create(now: Instant): Seed {
        val today = now.atZone(DateTimeUtils.ZONE).toLocalDate()
        fun at(daysFromToday: Long, hour: Int): Instant =
            today.plusDays(daysFromToday).atTime(hour, 0).atZone(DateTimeUtils.ZONE).toInstant()

        val created = now.minus(Duration.ofDays(14))

        val organizer = User(
            uid = "sample-organizer",
            fullName = "Carlo Reyes",
            email = ORGANIZER_EMAIL,
            contactNumber = "09170000000",
            role = Role.ORGANIZER,
            createdAt = created,
        )
        val participants = participantNames.mapIndexed { index, name ->
            User(
                uid = "sample-participant-${index + 1}",
                fullName = name,
                email = if (index == 0) PARTICIPANT_EMAIL else name.lowercase().replace(' ', '.') + "@eventflow.local",
                contactNumber = "0917000%04d".format(index + 1),
                role = Role.PARTICIPANT,
                createdAt = created,
            )
        }

        fun event(
            id: String,
            title: String,
            description: String,
            venue: String,
            start: Instant,
            end: Instant,
            capacity: Int,
            deadline: Instant,
            cutoff: Instant = start.minus(Duration.ofHours(24)),
            status: EventStatus = EventStatus.OPEN,
        ) = Event(
            eventId = id,
            title = title,
            description = description,
            venue = venue,
            startAt = start,
            endAt = end,
            capacity = capacity,
            registrationDeadline = deadline,
            cancellationCutoff = cutoff,
            status = status,
            organizerId = organizer.uid,
            createdAt = created,
            updatedAt = created,
            publishedAt = if (status == EventStatus.DRAFT) null else created,
            isSample = true,
        )

        // Starts in 20 hours: registration is still open, but the 24-hour
        // cancellation cutoff has already passed (demonstrates BR-08).
        val cleanupStart = now.plus(Duration.ofHours(20)).truncatedTo(ChronoUnit.HOURS)

        val events = listOf(
            event(
                id = "sample-event-livelihood",
                title = "Barangay Livelihood Fair",
                description = "Hands-on livelihood demonstrations: food processing, soap making and " +
                    "basic bookkeeping for small home businesses. Materials are provided.",
                venue = "Barangay Hall A, Banilad",
                start = at(10, 9), end = at(10, 16), capacity = 30,
                deadline = at(8, 17),
            ),
            event(
                id = "sample-event-first-aid",
                title = "First Aid Seminar",
                description = "Basic first aid and CPR led by volunteer nurses. Small group so every " +
                    "participant can practise on a training mannequin.",
                venue = "Parish Center",
                start = at(6, 13), end = at(6, 17), capacity = 5,
                deadline = at(5, 17),
            ),
            event(
                id = "sample-event-cleanup",
                title = "Community Clean-up Drive",
                description = "Coastal clean-up along the barangay shoreline. Gloves and sacks are " +
                    "provided; bring a water bottle and wear closed shoes.",
                venue = "Barangay Covered Court",
                start = cleanupStart, end = cleanupStart.plus(Duration.ofHours(4)), capacity = 40,
                deadline = cleanupStart.minus(Duration.ofHours(2)),
            ),
            event(
                id = "sample-event-youth",
                title = "Youth Leadership Workshop",
                description = "A half-day workshop for youth leaders on planning community projects, " +
                    "public speaking and teamwork.",
                venue = "SK Function Room",
                start = at(3, 9), end = at(3, 12), capacity = 25,
                // Deadline already passed: registration is refused (BR-07).
                deadline = now.minus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MINUTES),
            ),
            event(
                id = "sample-event-health",
                title = "Health Awareness Seminar",
                description = "Talks on hypertension and diabetes prevention, with free blood " +
                    "pressure screening.",
                venue = "Barangay Health Center",
                start = at(14, 8), end = at(14, 12), capacity = 60,
                deadline = at(12, 17),
                status = EventStatus.DRAFT,
            ),
        )

        val registrations = mutableListOf<Registration>()
        var counter = 0
        fun add(eventId: String, participantIndex: Int, status: RegistrationStatus, queue: Long? = null) {
            counter++
            val user = participants[participantIndex]
            val at = created.plus(Duration.ofHours(counter.toLong()))
            registrations += Registration(
                registrationId = "sample-reg-$counter",
                eventId = eventId,
                userId = user.uid,
                participantName = user.fullName,
                status = status,
                queueSequence = queue,
                registeredAt = at,
                cancelledAt = if (status == RegistrationStatus.CANCELLED) at.plus(Duration.ofHours(1)) else null,
            )
        }

        (0..11).forEach { add("sample-event-livelihood", it, RegistrationStatus.REGISTERED) }
        add("sample-event-livelihood", 12, RegistrationStatus.CANCELLED)

        (1..5).forEach { add("sample-event-first-aid", it, RegistrationStatus.REGISTERED) }
        add("sample-event-first-aid", 6, RegistrationStatus.WAITLISTED, queue = 1)
        add("sample-event-first-aid", 7, RegistrationStatus.WAITLISTED, queue = 2)

        add("sample-event-cleanup", 0, RegistrationStatus.REGISTERED)
        (8..13).forEach { add("sample-event-cleanup", it, RegistrationStatus.REGISTERED) }

        (2..9).forEach { add("sample-event-youth", it, RegistrationStatus.REGISTERED) }
        add("sample-event-youth", 10, RegistrationStatus.CANCELLED)

        // Derive the counters from the registrations so they are consistent from the start.
        val eventsWithCounts = events.map { event ->
            val forEvent = registrations.filter { it.eventId == event.eventId }
            event.copy(
                occupiedCount = forEvent.count { it.status.occupiesSeat },
                waitlistCount = forEvent.count { it.status == RegistrationStatus.WAITLISTED },
                waitlistSequence = forEvent.mapNotNull { it.queueSequence }.maxOrNull() ?: 0,
            )
        }

        return Seed(listOf(organizer) + participants, eventsWithCounts, registrations)
    }
}
