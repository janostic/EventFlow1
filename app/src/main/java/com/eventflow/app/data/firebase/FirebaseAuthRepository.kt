package com.eventflow.app.data.firebase

import com.eventflow.app.data.model.Role
import com.eventflow.app.data.model.User
import com.eventflow.app.data.repository.AuthRepository
import com.eventflow.app.data.repository.LoginResult
import com.eventflow.app.data.repository.RegisterResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.time.Instant

/**
 * Firebase Authentication (email + password) for the password check, and the
 * Firestore document `users/{uid}` for the profile (name, contact, role, active).
 * Passwords never touch Firestore; Firebase Auth stores them.
 */
class FirebaseAuthRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val clock: () -> Instant,
) : AuthRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private fun profileRef(uid: String) = db.collection(Collections.USERS).document(uid)

    override suspend fun login(email: String, password: String, role: Role): LoginResult = try {
        val uid = checkNotNull(auth.signInWithEmailAndPassword(email.trim(), password).await().user).uid
        val snapshot = profileRef(uid).get().await()
        val user = if (snapshot.exists()) snapshot.toUser() else null
        when {
            user == null -> signOutWith(LoginResult.ProfileMissing)
            !user.isActive -> signOutWith(LoginResult.AccountInactive)
            user.role != role -> signOutWith(LoginResult.RoleMismatch(user.role))
            else -> {
                _currentUser.value = user
                LoginResult.Success(user)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        LoginResult.InvalidCredentials // no such account, or disabled in the console
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        LoginResult.InvalidCredentials
    } catch (e: Exception) {
        auth.signOut()
        if (e.isNetworkProblem()) LoginResult.NetworkError else LoginResult.Failed
    }

    override suspend fun register(
        fullName: String,
        email: String,
        password: String,
        contactNumber: String,
        role: Role,
    ): RegisterResult {
        // Admin accounts are never self-service; the rules refuse them as well.
        if (role == Role.ADMIN) return RegisterResult.Failed
        return try {
            val firebaseUser = checkNotNull(auth.createUserWithEmailAndPassword(email.trim(), password).await().user)
            val user = User(
                uid = firebaseUser.uid,
                fullName = fullName.trim(),
                // Firebase normalises the address; the rules compare against it.
                email = firebaseUser.email ?: email.trim().lowercase(),
                contactNumber = contactNumber.trim(),
                role = role,
                isActive = true,
                createdAt = clock(),
            )
            try {
                profileRef(user.uid).set(user.toFirestore()).await()
            } catch (e: Exception) {
                // Without a profile the account is unusable: remove it so the email can be reused.
                runCatching { firebaseUser.delete().await() }
                auth.signOut()
                throw e
            }
            _currentUser.value = user
            RegisterResult.Success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            RegisterResult.EmailInUse
        } catch (e: FirebaseAuthWeakPasswordException) {
            RegisterResult.WeakPassword // checked before its parent class below
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            RegisterResult.InvalidEmail
        } catch (e: Exception) {
            when {
                e.isPermissionDenied() -> RegisterResult.ProfileRejected
                e.isNetworkProblem() -> RegisterResult.NetworkError
                else -> RegisterResult.Failed
            }
        }
    }

    override suspend fun restoreSession(): User? {
        _currentUser.value?.let { return it }
        val uid = auth.currentUser?.uid ?: return null
        return try {
            val snapshot = profileRef(uid).get().await()
            val user = if (snapshot.exists()) snapshot.toUser() else null
            if (user == null || !user.isActive) {
                auth.signOut()
                null
            } else {
                _currentUser.value = user
                user
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null // offline with no cached profile: show the sign-in form
        }
    }

    override fun logout() {
        auth.signOut()
        _currentUser.value = null
    }

    private fun signOutWith(result: LoginResult): LoginResult {
        auth.signOut()
        return result
    }
}
