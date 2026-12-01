package com.muthukumar.northstar.data

import kotlinx.coroutines.flow.StateFlow

data class Account(val uid: String, val email: String, val verified: Boolean)

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val account: Account) : AuthState
}

/** A friendly error for the sign-in screens; [field] says which input to mark. */
class AuthError(message: String, val field: Field = Field.None) : Exception(message) {
    enum class Field { None, Email, Password }
}

interface AuthService {
    val state: StateFlow<AuthState>
    suspend fun signIn(email: String, password: String)
    suspend fun createAccount(email: String, password: String)
    suspend fun sendReset(email: String)
    suspend fun sendVerification()
    suspend fun reload()
    fun signOut()
    suspend fun deleteAccount(password: String)
}
