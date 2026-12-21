package com.eventflow.app.data.repository

import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import kotlinx.coroutines.flow.StateFlow

sealed interface LoginResult {
    data class Success(val user: User) : LoginResult
    data class RoleMismatch(val registeredRole: Role) : LoginResult
    data object AccountInactive : LoginResult
    data object InvalidCredentials : LoginResult

    /** Signed in to Firebase Auth but there is no `users/{uid}` profile. */
    data object ProfileMissing : LoginResult
    data object NetworkError : LoginResult
    data object Failed : LoginResult
}

sealed interface RegisterResult {
    data class Success(val user: User) : RegisterResult
    data object EmailInUse : RegisterResult
    data object WeakPassword : RegisterResult
    data object InvalidEmail : RegisterResult

    /** Firestore refused to save the profile: usually the security rules are not published. */
    data object ProfileRejected : RegisterResult
    data object NetworkError : RegisterResult
    data object Failed : RegisterResult
}

interface AuthRepository {
    /** The signed-in user, or null. */
    val currentUser: StateFlow<User?>

    /**
     * [role] is the role chosen on the login screen. It must match the role
     * stored in the user's profile, otherwise [LoginResult.RoleMismatch].
     * Local mode creates an account for unknown emails; Firebase mode checks
     * the password with Firebase Authentication.
     */
    suspend fun login(email: String, password: String, role: Role): LoginResult

    /** Creates the account and its profile, then signs in. [role] is PARTICIPANT or ORGANIZER. */
    suspend fun register(
        fullName: String,
        email: String,
        password: String,
        contactNumber: String,
        role: Role,
    ): RegisterResult

    /**
     * Loads the profile of a session kept from an earlier app run (Firebase keeps
     * the sign-in on the device). Returns the user, or null if nobody is signed in.
     */
    suspend fun restoreSession(): User?

    fun logout()
}
