package com.muthukumar.northstar.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class FirebaseAuthService(private val auth: FirebaseAuth = FirebaseAuth.getInstance()) : AuthService {
    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    override val state: StateFlow<AuthState> = _state.asStateFlow()

    init {
        auth.addAuthStateListener { publish(it.currentUser) }
    }

    private fun publish(u: FirebaseUser?) {
        _state.value = if (u == null) AuthState.SignedOut else AuthState.SignedIn(Account(u.uid, u.email.orEmpty(), u.isEmailVerified))
    }

    override suspend fun signIn(email: String, password: String) = friendly {
        auth.signInWithEmailAndPassword(email.trim(), password).await(); Unit
    }

    override suspend fun createAccount(email: String, password: String) = friendly {
        val r = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        runCatching { r.user?.sendEmailVerification()?.await() }
        Unit
    }

    override suspend fun sendReset(email: String) = friendly { auth.sendPasswordResetEmail(email.trim()).await(); Unit }

    override suspend fun sendVerification() = friendly { auth.currentUser?.sendEmailVerification()?.await(); Unit }

    override suspend fun reload() {
        runCatching { auth.currentUser?.reload()?.await() }
        publish(auth.currentUser)
    }

    override fun signOut() = auth.signOut()

    override suspend fun deleteAccount(password: String) = friendly {
        val u = auth.currentUser ?: return@friendly
        u.reauthenticate(EmailAuthProvider.getCredential(u.email.orEmpty(), password)).await()
        u.delete().await()
        Unit
    }

    /** Maps Firebase exceptions to short, human messages tied to the field that needs fixing. */
    private suspend fun <T> friendly(block: suspend () -> T): T = try {
        block()
    } catch (e: FirebaseAuthWeakPasswordException) {
        throw AuthError("Use at least 8 characters.", AuthError.Field.Password)
    } catch (e: FirebaseAuthUserCollisionException) {
        throw AuthError("There's already an account with this email. Sign in instead.", AuthError.Field.Email)
    } catch (e: FirebaseAuthInvalidUserException) {
        throw AuthError("No account with this email.", AuthError.Field.Email)
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        if (e.errorCode == "ERROR_INVALID_EMAIL") throw AuthError("That doesn't look like an email address.", AuthError.Field.Email)
        throw AuthError("Email or password is wrong.", AuthError.Field.Password)
    } catch (e: FirebaseTooManyRequestsException) {
        throw AuthError("Too many attempts. Wait a minute and try again.")
    } catch (e: FirebaseNetworkException) {
        throw AuthError("You're offline. Connect to sign in.")
    }
}
