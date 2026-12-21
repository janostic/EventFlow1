package com.eventflow.app.data

import com.eventflow.app.TestData
import com.eventflow.app.TestData.NOW
import com.eventflow.app.data.local.LocalAuthRepository
import com.eventflow.app.data.local.LocalDataStore
import com.eventflow.app.data.local.LocalEventRepository
import com.eventflow.app.data.local.SampleData
import com.eventflow.app.data.model.EventStatus
import com.eventflow.app.data.model.Role
import com.eventflow.app.data.repository.LoginResult
import com.eventflow.app.data.repository.RegisterResult
import com.eventflow.app.utils.ValidationUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthAndQueryTest {

    private fun emptyStore() =
        LocalDataStore(SampleData.Seed(users = emptyList(), events = emptyList(), registrations = emptyList()))

    @Test
    fun `register creates a profile, signs in, and keeps the role for later logins`() = runBlocking {
        val auth = LocalAuthRepository(emptyStore(), { NOW }, latencyMs = 0)

        val result = auth.register("Ana Cruz", "Ana@Example.com", "secret1", "0917 123 4567", Role.ORGANIZER)
        val user = (result as RegisterResult.Success).user
        assertEquals("ana@example.com", user.email)
        assertEquals(Role.ORGANIZER, user.role)
        assertEquals(user, auth.currentUser.value)

        auth.logout()
        assertNull(auth.restoreSession())
        assertEquals(LoginResult.RoleMismatch(Role.ORGANIZER), auth.login("ana@example.com", "secret1", Role.PARTICIPANT))
        assertTrue(auth.login("ana@example.com", "secret1", Role.ORGANIZER) is LoginResult.Success)
    }

    @Test
    fun `register refuses a taken email and admin accounts`() = runBlocking {
        val auth = LocalAuthRepository(emptyStore(), { NOW }, latencyMs = 0)
        auth.register("Ana Cruz", "ana@example.com", "secret1", "", Role.PARTICIPANT)

        assertEquals(RegisterResult.EmailInUse, auth.register("Other", "ANA@example.com", "secret1", "", Role.PARTICIPANT))
        assertEquals(RegisterResult.Failed, auth.register("Root", "root@example.com", "secret1", "", Role.ADMIN))
    }

    @Test
    fun `participants see only published events, organizers see all of their own`() = runBlocking {
        val open = TestData.event().copy(eventId = "open")
        val draft = TestData.event().copy(eventId = "draft", status = EventStatus.DRAFT)
        val cancelled = TestData.event().copy(eventId = "cancelled", status = EventStatus.CANCELLED)
        val someoneElses = TestData.event().copy(eventId = "other", organizerId = "org-2")
        val store = LocalDataStore(
            SampleData.Seed(users = emptyList(), events = listOf(open, draft, cancelled, someoneElses), registrations = emptyList())
        )
        val repo = LocalEventRepository(store, latencyMs = 0)

        assertEquals(setOf("open", "other"), repo.observePublishedEvents().first().map { it.eventId }.toSet())
        assertEquals(
            setOf("open", "draft", "cancelled"),
            repo.observeOrganizerEvents(open.organizerId).first().map { it.eventId }.toSet(),
        )
    }

    @Test
    fun `contact number is optional but must look like a phone number`() {
        assertTrue(ValidationUtils.isValidContactNumber(""))
        assertTrue(ValidationUtils.isValidContactNumber("+63 917 123 4567"))
        assertTrue(ValidationUtils.isValidContactNumber("(02) 8123-4567"))
        assertFalse(ValidationUtils.isValidContactNumber("12345"))
        assertFalse(ValidationUtils.isValidContactNumber("call me"))
        assertFalse(ValidationUtils.isValidContactNumber("1234567890123456"))
    }
}
