package com.uqac.android.dessincolabo.ui.viewmodel

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.uqac.android.dessincolabo.network.GestionnaireRealtime
import com.uqac.android.dessincolabo.data.ElementTableauBdd
import com.uqac.android.dessincolabo.data.PaquetTraitDirect
import com.uqac.android.dessincolabo.data.ProfilUtilisateurBdd
import com.uqac.android.dessincolabo.data.ProprietesTraitBdd
import com.uqac.android.dessincolabo.repository.AuthRepository
import com.uqac.android.dessincolabo.repository.TableauRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.hypot
import com.uqac.android.dessincolabo.data.PaquetEtatInitialComplet

class TableauViewModel(
    val tableauId: String,
    val nomTableau: String,
    private val tableauRepository: TableauRepository = TableauRepository(),
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    val monUtilisateurId: String = authRepository.getUtilisateurActuelId() ?: UUID.randomUUID().toString()

    // États du tableau et sauvegarde
    var estAJour by mutableStateOf(true)
        private set
    var sauvegardeEnCours by mutableStateOf(false)
        private set
    var erreurSauvegarde by mutableStateOf<String?>(null)
        private set

    // Traits normalisés (0f..1f)
    val mesTraits = mutableStateListOf<List<Offset>>()
    val traitEnCours = mutableStateListOf<Offset>()
    val traitsAutres = mutableStateMapOf<String, MutableList<Offset>>()

    private val pointsEnAttente = mutableListOf<List<Float>>()
    private var traitActuelId = ""

    // États du dialogue collaborateurs
    var afficherDialogueCollaborateurs by mutableStateOf(false)
        private set
    var tousLesProfils by mutableStateOf<List<ProfilUtilisateurBdd>>(emptyList())
        private set
    val membresActuels = mutableStateMapOf<String, String>()
    var chargementCollaborateurs by mutableStateOf(false)
        private set
    var actionCollaborateurEnCoursId by mutableStateOf<String?>(null)
        private set
    var messageErreurCollaborateurs by mutableStateOf<String?>(null)
        private set

    private var jobEnvoi: Job? = null

    var afficherConfirmationEffacement by mutableStateOf(false)
        private set
    var afficherConfirmationQuitter by mutableStateOf(false)
        private set

    private var etatInitialSynchronise = false

    private val gestionnaireRealtime: GestionnaireRealtime = GestionnaireRealtime(
        tableauId = tableauId,
        nomTableau = nomTableau,
        monUtilisateurId = monUtilisateurId,
        scope = viewModelScope,
        onPaquetRecu = { paquet ->
            val listePoints = traitsAutres.getOrPut(paquet.traitId) { mutableStateListOf() }
            paquet.points.forEach { coord ->
                if (coord.size == 2) {
                    listePoints.add(Offset(coord[0], coord[1]))
                }
            }
            estAJour = false
        },
        onStatutSauvegardeRecu = { nouveauStatut ->
            estAJour = nouveauStatut
            erreurSauvegarde = null
        },
        onEffacementRecu = {
            viderTraitsLocaux()
            estAJour = false
        },
        onDemandeEtatInitialRecue = {
            if (!estAJour) {
                val tousLesTraitsActuels = buildList {
                    addAll(mesTraits)
                    addAll(traitsAutres.values.map { it.toList() })
                    if (traitEnCours.isNotEmpty()) {
                        add(traitEnCours.toList())
                    }
                }.map { ratios ->
                    ratios.map { listOf(it.x, it.y) }
                }

                viewModelScope.launch {
                    gestionnaireRealtime.envoyerEtatInitialComplet(
                        PaquetEtatInitialComplet(
                            expediteurId = monUtilisateurId,
                            estAJour = false,
                            traits = tousLesTraitsActuels
                        )
                    )
                }
            }
        },
        onEtatInitialCompletRecu = { etat ->
            if (!etatInitialSynchronise && estAJour) {
                etatInitialSynchronise = true
                viderTraitsLocaux()
                etat.traits.forEach { listeCoords ->
                    val ratios = listeCoords.mapNotNull { coord ->
                        if (coord.size == 2) Offset(coord[0], coord[1]) else null
                    }
                    if (ratios.isNotEmpty()) {
                        mesTraits.add(ratios)
                    }
                }
                estAJour = etat.estAJour
            }
        }
    )
    private fun viderTraitsLocaux() {
        mesTraits.clear()
        traitEnCours.clear()
        traitsAutres.clear()
        pointsEnAttente.clear()
        traitActuelId = ""
    }

    // 3. Action déclenchée par l'utilisateur qui clique sur la corbeille
    fun effacerTableau() {
        if (mesTraits.isNotEmpty() || traitsAutres.isNotEmpty()) {
            viderTraitsLocaux()
            estAJour = false
            viewModelScope.launch {
                gestionnaireRealtime.diffuserEffacementTableau()
            }
        }
    }

    init {
        chargerElementsInitiaux()
        demarrerRealtime()
    }

    private fun chargerElementsInitiaux() {
        viewModelScope.launch {
            try {
                val elements = tableauRepository.recupererElementsTableau(tableauId)
                mesTraits.clear()
                traitsAutres.clear()
                elements.filter { it.typeElement == "trait" }.forEach { el ->
                    val ratios = el.proprietes.points.mapNotNull { coord ->
                        if (coord.size == 2) Offset(coord[0], coord[1]) else null
                    }
                    if (ratios.isNotEmpty()) {
                        mesTraits.add(ratios)
                    }
                }
                estAJour = true
            } catch (e: Exception) {
                Log.e("TableauViewModel", "Erreur chargement BDD pour le tableau $tableauId", e)
            }
        }
    }

    private fun demarrerRealtime() {
        viewModelScope.launch {
            try {
                gestionnaireRealtime.connecter()
            } catch (e: Exception) {
                Log.e("TableauViewModel", "Échec connexion WebSocket au tableau $nomTableau", e)
            }
        }

        jobEnvoi = viewModelScope.launch {
            while (isActive) {
                delay(60L)
                if (pointsEnAttente.isNotEmpty() && traitActuelId.isNotEmpty()) {
                    val lot = pointsEnAttente.toList()
                    pointsEnAttente.clear()
                    gestionnaireRealtime.envoyerPaquet(
                        PaquetTraitDirect(
                            traitId = traitActuelId,
                            auteurId = monUtilisateurId,
                            couleurHex = "#000000",
                            epaisseur = 8f,
                            points = lot
                        )
                    )
                }
            }
        }
    }

    // --- Actions de dessin ---
    fun demarrerTrait(ratio: Offset) {
        traitActuelId = UUID.randomUUID().toString()
        traitEnCours.clear()
        traitEnCours.add(ratio)
        pointsEnAttente.add(listOf(ratio.x, ratio.y))
        estAJour = false
    }

    fun ajouterPointTrait(ratio: Offset) {
        val dernier = traitEnCours.lastOrNull()
        if (dernier == null || hypot(ratio.x - dernier.x, ratio.y - dernier.y) >= 0.003f) {
            traitEnCours.add(ratio)
            pointsEnAttente.add(listOf(ratio.x, ratio.y))
        }
    }

    fun terminerTrait() {
        if (traitEnCours.isNotEmpty()) {
            mesTraits.add(traitEnCours.toList())
            traitEnCours.clear()
        }

        val restants = pointsEnAttente.toList()
        pointsEnAttente.clear()
        val idFinal = traitActuelId
        traitActuelId = ""

        if (restants.isNotEmpty() && idFinal.isNotEmpty()) {
            viewModelScope.launch {
                gestionnaireRealtime.envoyerPaquet(
                    PaquetTraitDirect(
                        traitId = idFinal,
                        auteurId = monUtilisateurId,
                        couleurHex = "#000000",
                        epaisseur = 8f,
                        points = restants,
                        estTermine = true
                    )
                )
            }
        }
    }

    fun annulerTraitEnCours() {
        if (traitEnCours.isNotEmpty()) {
            mesTraits.add(traitEnCours.toList())
            traitEnCours.clear()
        }
        pointsEnAttente.clear()
        traitActuelId = ""
    }

    fun sauvegarderTableauGlobal() {
        if (sauvegardeEnCours || estAJour) return
        sauvegardeEnCours = true
        erreurSauvegarde = null

        viewModelScope.launch {
            try {
                val tousLesTraits = buildList {
                    addAll(mesTraits)
                    addAll(traitsAutres.values.map { it.toList() })
                }.filter { it.isNotEmpty() }

                val auteurActuel = authRepository.getUtilisateurActuelId()
                val lignesBdd = tousLesTraits.mapIndexed { index, ratios ->
                    ElementTableauBdd(
                        tableauId = tableauId,
                        auteurId = auteurActuel,
                        typeElement = "trait",
                        couleurHex = "#000000",
                        epaisseur = 8.0f,
                        zIndex = index,
                        proprietes = ProprietesTraitBdd(
                            points = ratios.map { listOf(it.x, it.y) }
                        )
                    )
                }

                tableauRepository.sauvegarderElementsTableau(tableauId, lignesBdd)
                estAJour = true
                gestionnaireRealtime.diffuserStatutSauvegarde(estAJour = true)
            } catch (e: Exception) {
                erreurSauvegarde = "Échec sauvegarde"
                Log.e("TableauViewModel", "Erreur lors de la sauvegarde BDD", e)
            } finally {
                sauvegardeEnCours = false
            }
        }
    }

    // --- Gestion des collaborateurs ---
    fun ouvrirDialogueCollaborateurs() {
        afficherDialogueCollaborateurs = true
        chargerCollaborateurs()
    }

    fun fermerDialogueCollaborateurs() {
        afficherDialogueCollaborateurs = false
    }

    fun chargerCollaborateurs() {
        chargementCollaborateurs = true
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                val profils = tableauRepository.recupererTousLesProfils()
                val collaborateurs = tableauRepository.recupererCollaborateurs(tableauId)

                tousLesProfils = profils
                membresActuels.clear()
                collaborateurs.forEach { c ->
                    membresActuels[c.utilisateurId] = c.role
                }
            } catch (e: Exception) {
                messageErreurCollaborateurs = "Impossible de charger les utilisateurs."
                Log.e("TableauViewModel", "Erreur chargement collaborateurs", e)
            } finally {
                chargementCollaborateurs = false
            }
        }
    }

    fun ajouterCollaborateur(profilId: String) {
        actionCollaborateurEnCoursId = profilId
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                tableauRepository.ajouterCollaborateur(tableauId, profilId, "editeur")
                membresActuels[profilId] = "editeur"
            } catch (e: Exception) {
                messageErreurCollaborateurs = "Seul le propriétaire peut ajouter des membres."
            } finally {
                actionCollaborateurEnCoursId = null
            }
        }
    }

    fun retirerCollaborateur(profilId: String) {
        actionCollaborateurEnCoursId = profilId
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                tableauRepository.retirerCollaborateur(tableauId, profilId)
                membresActuels.remove(profilId)
            } catch (e: Exception) {
                messageErreurCollaborateurs = "Seul le propriétaire peut retirer un accès."
            } finally {
                actionCollaborateurEnCoursId = null
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        jobEnvoi?.cancel()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                gestionnaireRealtime.deconnecter()
            } catch (_: Exception) { }
        }
    }

    companion object {
        fun provideFactory(tableauId: String, nomTableau: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TableauViewModel(tableauId = tableauId, nomTableau = nomTableau) as T
                }
            }
    }

    fun demanderEffacementTableau() {
        if (mesTraits.isNotEmpty() || traitsAutres.isNotEmpty()) {
            afficherConfirmationEffacement = true
        }
    }

    fun annulerEffacementTableau() {
        afficherConfirmationEffacement = false
    }

    fun confirmerEffacementTableau() {
        afficherConfirmationEffacement = false
        effacerTableau()
    }

    fun tenterRetour(onRetourEffectif: () -> Unit) {
        if (estAJour) {
            onRetourEffectif()
        } else {
            afficherConfirmationQuitter = true
        }
    }

    fun annulerQuitter() {
        afficherConfirmationQuitter = false
    }

    fun confirmerQuitterSansSauvegarder(onRetourEffectif: () -> Unit) {
        afficherConfirmationQuitter = false
        onRetourEffectif()
    }

    fun sauvegarderEtQuitter(onRetourEffectif: () -> Unit) {
        if (sauvegardeEnCours) return
        sauvegardeEnCours = true
        erreurSauvegarde = null

        viewModelScope.launch {
            try {
                val tousLesTraits = buildList {
                    addAll(mesTraits)
                    addAll(traitsAutres.values.map { it.toList() })
                }.filter { it.isNotEmpty() }

                val auteurActuel = authRepository.getUtilisateurActuelId()
                val lignesBdd = tousLesTraits.mapIndexed { index, ratios ->
                    ElementTableauBdd(
                        tableauId = tableauId,
                        auteurId = auteurActuel,
                        typeElement = "trait",
                        couleurHex = "#000000",
                        epaisseur = 8.0f,
                        zIndex = index,
                        proprietes = ProprietesTraitBdd(
                            points = ratios.map { listOf(it.x, it.y) }
                        )
                    )
                }

                tableauRepository.sauvegarderElementsTableau(tableauId, lignesBdd)
                estAJour = true
                gestionnaireRealtime.diffuserStatutSauvegarde(estAJour = true)
                afficherConfirmationQuitter = false
                onRetourEffectif()
            } catch (e: Exception) {
                erreurSauvegarde = "Échec sauvegarde"
                Log.e("TableauViewModel", "Erreur lors de la sauvegarde avant de quitter", e)
            } finally {
                sauvegardeEnCours = false
            }
        }
    }
}