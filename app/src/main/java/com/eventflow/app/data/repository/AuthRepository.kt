package com.eventflow.app.data.repository

import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import kotlinx.coroutines.flow.StateFlow

sealed interface LoginResult {
    data class Success(val user: User) : LoginResult
    data class RoleMismatch(val registeredRole: Role) : LoginResult
    data object AccountInactive : LoginResult
}

interface AuthRepository {
    /** The signed-in user, or null. */
    val currentUser: StateFlow<User?>

    /**
     * Phase 1: [role] is the mock role chosen on the login screen (proposal §12).
     * Phase 2 replaces this with Firebase Authentication and reads the role from
     * the user's Firestore profile instead.
     */
    suspend fun login(email: String, password: String, role: Role): LoginResult

    fun logout()
}
