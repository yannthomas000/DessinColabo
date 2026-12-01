package com.uqac.android.dessincolabo.ui.viewmodel

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uqac.android.dessincolabo.repository.AuthRepository
import com.uqac.android.dessincolabo.repository.TableauRepository
import com.uqac.android.dessincolabo.ui.ecrans.TableauApercu
import kotlinx.coroutines.launch

class AccueilViewModel(
    private val tableauRepository: TableauRepository = TableauRepository(),
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    val tableaux = mutableStateListOf<TableauApercu>()
    var chargement by mutableStateOf(true)
        private set
    var afficherDialogueCreation by mutableStateOf(false)
        private set
    var nouveauNomTableau by mutableStateOf("")
        private set
    var creationEnCours by mutableStateOf(false)
        private set

    init {
        chargerTableaux()
    }

    fun ouvrirDialogueCreation() {
        nouveauNomTableau = ""
        afficherDialogueCreation = true
    }

    fun fermerDialogueCreation() {
        if (!creationEnCours) {
            afficherDialogueCreation = false
        }
    }

    fun onNomTableauChange(nom: String) {
        nouveauNomTableau = nom
    }

    fun chargerTableaux() {
        chargement = true
        viewModelScope.launch {
            try {
                val resultats = tableauRepository.recupererTableaux()
                tableaux.clear()
                resultats.forEach { t ->
                    val idValide = t.id ?: return@forEach
                    val couleur = try {
                        Color(t.couleurApercu.toColorInt())
                    } catch (_: Exception) {
                        Color(0xFF4F46E5)
                    }
                    tableaux.add(
                        TableauApercu(
                            id = idValide,
                            nom = t.nom,
                            derniereModif = t.modifieLe?.take(10) ?: "Récent",
                            couleursUtilisateurs = listOf(couleur),
                            couleurTraitApercu = couleur
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("AccueilViewModel", "Erreur chargement des tableaux", e)
            } finally {
                chargement = false
            }
        }
    }

    fun creerTableau(onTableauCree: (TableauApercu) -> Unit) {
        if (nouveauNomTableau.isBlank() || creationEnCours) return
        creationEnCours = true
        viewModelScope.launch {
            try {
                val cree = tableauRepository.creerTableau(nouveauNomTableau)
                afficherDialogueCreation = false
                chargerTableaux()

                cree.id?.let { uuid ->
                    onTableauCree(
                        TableauApercu(
                            id = uuid,
                            nom = cree.nom,
                            derniereModif = "À l'instant",
                            couleursUtilisateurs = listOf(Color(0xFF4F46E5)),
                            couleurTraitApercu = Color(0xFF4F46E5)
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("AccueilViewModel", "Erreur création tableau", e)
            } finally {
                creationEnCours = false
            }
        }
    }

    fun deconnecter() {
        viewModelScope.launch {
            authRepository.deconnecter()
        }
    }
}