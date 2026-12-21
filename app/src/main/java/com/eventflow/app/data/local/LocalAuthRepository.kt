package com.eventflow.app.data.local

import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.LoginResult
import com.eventflow.app.data.repository.RegisterResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.util.UUID

/**
 * Phase 1 only. There is no real authentication: the password is validated
 * for format by the screen but not checked. Sample accounts keep their role;
 * any other email creates a local account with the chosen mock role.
 */
class LocalAuthRepository(
    private val store: LocalDataStore,
    private val clock: () -> Instant,
    private val latencyMs: Long = 400,
) : AuthRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    override suspend fun login(email: String, password: String, role: Role): LoginResult {
        delay(latencyMs)
        val key = email.trim().lowercase()
        val existing = store.users.value[key]

        val user = when {
            existing == null -> createLocalUser(key, role)
            !existing.isActive -> return LoginResult.AccountInactive
            existing.role != role -> return LoginResult.RoleMismatch(existing.role)
            else -> existing
        }
        _currentUser.value = user
        return LoginResult.Success(user)
    }

    override suspend fun register(
        fullName: String,
        email: String,
        password: String,
        contactNumber: String,
        role: Role,
    ): RegisterResult {
        delay(latencyMs)
        val key = email.trim().lowercase()
        if (role == Role.ADMIN) return RegisterResult.Failed
        if (store.users.value.containsKey(key)) return RegisterResult.EmailInUse
        val user = User(
            uid = "local-${UUID.randomUUID()}",
            fullName = fullName.trim(),
            email = key,
            contactNumber = contactNumber.trim(),
            role = role,
            createdAt = clock(),
        )
        store.users.update { it + (key to user) }
        _currentUser.value = user
        return RegisterResult.Success(user)
    }

    /** Nothing survives a restart in local mode, so only the in-memory session counts. */
    override suspend fun restoreSession(): User? = _currentUser.value

    override fun logout() {
        _currentUser.value = null
    }

    private fun createLocalUser(email: String, role: Role): User {
        val name = email.substringBefore('@')
            .split('.', '_', '-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.titlecase() } }
            .ifBlank { "EventFlow User" }
        val user = User(
            uid = "local-${UUID.randomUUID()}",
            fullName = name,
            email = email,
            role = role,
            createdAt = clock(),
        )
        store.users.update { it + (email to user) }
        return user
    }
}
