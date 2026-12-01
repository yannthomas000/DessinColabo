package com.uqac.android.dessincolabo.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uqac.android.dessincolabo.repository.AuthRepository
import kotlinx.coroutines.launch

class ConnexionViewModel(
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    var email by mutableStateOf("")
        private set
    var motDePasse by mutableStateOf("")
        private set
    var estEnModeInscription by mutableStateOf(false)
        private set
    var chargement by mutableStateOf(false)
        private set
    var messageErreur by mutableStateOf<String?>(null)
        private set

    fun onEmailChange(nouvelEmail: String) {
        email = nouvelEmail
    }

    fun onMotDePasseChange(nouveauMdp: String) {
        motDePasse = nouveauMdp
    }

    fun basculerModeInscription() {
        estEnModeInscription = !estEnModeInscription
        messageErreur = null
    }

    fun soumettre(onSucces: () -> Unit) {
        chargement = true
        messageErreur = null
        viewModelScope.launch {
            try {
                if (estEnModeInscription) {
                    authRepository.inscrire(email, motDePasse)
                } else {
                    authRepository.connecter(email, motDePasse)
                }
                onSucces()
            } catch (e: Exception) {
                messageErreur = "Erreur : ${e.localizedMessage ?: "Vérifie tes identifiants"}"
            } finally {
                chargement = false
            }
        }
    }
}