package com.uqac.android.dessincolabo.network

import android.util.Log
import com.uqac.android.dessincolabo.data.PaquetDemandeEtatInitial
import com.uqac.android.dessincolabo.data.PaquetEffacementTableau
import com.uqac.android.dessincolabo.data.PaquetEtatInitialComplet
import com.uqac.android.dessincolabo.data.PaquetStatutSauvegarde
import com.uqac.android.dessincolabo.data.PaquetTraitDirect
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import com.uqac.android.dessincolabo.data.PaquetSuppressionElement

class GestionnaireRealtime(
    private val tableauId: String,
    private val nomTableau: String,
    private val monUtilisateurId: String,
    private val scope: CoroutineScope,
    private val onPaquetRecu: (PaquetTraitDirect) -> Unit,
    private val onStatutSauvegardeRecu: (Boolean) -> Unit,
    private val onEffacementRecu: () -> Unit,
    private val onSuppressionElementRecue: (String) -> Unit,
    private val onDemandeEtatInitialRecue: (String) -> Unit,
    private val onEtatInitialCompletRecu: (PaquetEtatInitialComplet) -> Unit
) {
    private var canal: RealtimeChannel? = null

    suspend fun connecter() {
        val nomCanal = "tableau_$tableauId"
        Log.d("RealtimeTableau", "Connexion au canal $nomCanal (userId=$monUtilisateurId)...")

        if (SupabaseManager.client.realtime.status.value != Realtime.Status.CONNECTED) {
            SupabaseManager.client.realtime.connect()
        }

        val nouveauCanal = SupabaseManager.client.channel(nomCanal) {
            broadcast {
                acknowledgeBroadcasts = false
                receiveOwnBroadcasts = false
            }
        }

        // Réception des traits et formes en direct
        nouveauCanal.broadcastFlow<PaquetTraitDirect>(event = "trait_direct")
            .onEach { paquet ->
                Log.d("RealtimeTableau", "REÇU trait_direct (${paquet.typeElement}, ${paquet.points.size} pts) de ${paquet.auteurId}")
                if (paquet.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onPaquetRecu(paquet)
                    }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux trait_direct", e) }
            .launchIn(scope)

        // Réception du statut de sauvegarde globale
        nouveauCanal.broadcastFlow<PaquetStatutSauvegarde>(event = "etat_sauvegarde")
            .onEach { statut ->
                Log.d("RealtimeTableau", "REÇU etat_sauvegarde = ${statut.estAJour} de ${statut.auteurId}")
                if (statut.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onStatutSauvegardeRecu(statut.estAJour)
                    }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux etat_sauvegarde", e) }
            .launchIn(scope)

        // Réception de l'effacement complet du tableau
        nouveauCanal.broadcastFlow<PaquetEffacementTableau>(event = "effacer_tableau")
            .onEach { paquet ->
                Log.d("RealtimeTableau", "REÇU effacer_tableau de ${paquet.auteurId}")
                if (paquet.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onEffacementRecu()
                    }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux effacer_tableau", e) }
            .launchIn(scope)

        // Réception d'une demande d'état initial par un nouvel arrivant
        nouveauCanal.broadcastFlow<PaquetDemandeEtatInitial>(event = "demande_etat_initial")
            .onEach { demande ->
                Log.d("RealtimeTableau", "REÇU demande_etat_initial de ${demande.demandeurId}")
                if (demande.demandeurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onDemandeEtatInitialRecue(demande.demandeurId)
                    }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux demande_etat_initial", e) }
            .launchIn(scope)

        // Réception de l'état complet envoyé par un collaborateur déjà présent
        nouveauCanal.broadcastFlow<PaquetEtatInitialComplet>(event = "etat_initial_complet")
            .onEach { etat ->
                Log.d("RealtimeTableau", "REÇU etat_initial_complet (${etat.traits.size} éléments) de ${etat.expediteurId}")
                if (etat.expediteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onEtatInitialCompletRecu(etat)
                    }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux etat_initial_complet", e) }
            .launchIn(scope)

        nouveauCanal.broadcastFlow<PaquetSuppressionElement>(event = "supprimer_element")
            .onEach { paquet ->
                Log.d("RealtimeTableau", "REÇU supprimer_element (${paquet.elementId}) de ${paquet.auteurId}")
                if (paquet.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onSuppressionElementRecue(paquet.elementId)
                    }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux supprimer_element", e) }
            .launchIn(scope)

        nouveauCanal.subscribe(blockUntilSubscribed = true)
        canal = nouveauCanal
        Log.i("RealtimeTableau", "CONNECTÉ au tableau '$nomTableau' (canal=$nomCanal)")

        demanderEtatInitial()
    }

    suspend fun envoyerPaquet(paquet: PaquetTraitDirect) {
        val c = canal
        if (c == null) {
            Log.w("RealtimeTableau", "Envoi trait_direct ignoré : canal non connecté")
            return
        }
        try {
            c.broadcast(event = "trait_direct", message = paquet)
            Log.d("RealtimeTableau", "ENVOI trait_direct (${paquet.typeElement}, ${paquet.points.size} pts)")
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur envoi trait_direct", e)
        }
    }

    suspend fun diffuserStatutSauvegarde(estAJour: Boolean) {
        try {
            canal?.broadcast(
                event = "etat_sauvegarde",
                message = PaquetStatutSauvegarde(auteurId = monUtilisateurId, estAJour = estAJour)
            )
            Log.d("RealtimeTableau", "ENVOI etat_sauvegarde = $estAJour")
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur diffusion statut sauvegarde", e)
        }
    }

    suspend fun diffuserEffacementTableau() {
        try {
            canal?.broadcast(
                event = "effacer_tableau",
                message = PaquetEffacementTableau(auteurId = monUtilisateurId)
            )
            Log.d("RealtimeTableau", "ENVOI effacer_tableau")
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur diffusion effacement tableau", e)
        }
    }

    suspend fun demanderEtatInitial() {
        try {
            canal?.broadcast(
                event = "demande_etat_initial",
                message = PaquetDemandeEtatInitial(demandeurId = monUtilisateurId)
            )
            Log.d("RealtimeTableau", "ENVOI demande_etat_initial")
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur envoi demande_etat_initial", e)
        }
    }

    suspend fun envoyerEtatInitialComplet(etat: PaquetEtatInitialComplet) {
        try {
            canal?.broadcast(
                event = "etat_initial_complet",
                message = etat
            )
            Log.d("RealtimeTableau", "ENVOI etat_initial_complet (${etat.traits.size} éléments)")
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur envoi etat_initial_complet", e)
        }
    }

    suspend fun deconnecter() {
        canal?.unsubscribe()
        canal = null
        Log.i("RealtimeTableau", "DÉCONNECTÉ du tableau '$nomTableau'")
    }

    suspend fun diffuserSuppressionElement(elementId: String) {
        try {
            canal?.broadcast(
                event = "supprimer_element",
                message = PaquetSuppressionElement(
                    auteurId = monUtilisateurId,
                    elementId = elementId
                )
            )
            Log.d("RealtimeTableau", "ENVOI supprimer_element ($elementId)")
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur diffusion suppression élément", e)
        }
    }
}