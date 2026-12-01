package com.uqac.android.dessincolabo.repository

import com.uqac.android.dessincolabo.network.SupabaseManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.StateFlow

class AuthRepository {
    private val auth = SupabaseManager.client.auth

    val sessionStatus: StateFlow<SessionStatus> = auth.sessionStatus

    fun getUtilisateurActuelId(): String? = auth.currentUserOrNull()?.id

    suspend fun connecter(email: String, motDePasse: String) {
        auth.signInWith(Email) {
            this.email = email.trim()
            this.password = motDePasse
        }
    }

    suspend fun inscrire(email: String, motDePasse: String) {
        auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = motDePasse
        }
    }

    suspend fun deconnecter() {
        auth.signOut()
    }
}