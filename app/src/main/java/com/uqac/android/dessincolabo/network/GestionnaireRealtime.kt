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

class GestionnaireRealtime(
    private val tableauId: String,
    private val nomTableau: String,
    private val monUtilisateurId: String,
    private val scope: CoroutineScope,
    private val onPaquetRecu: (PaquetTraitDirect) -> Unit,
    private val onStatutSauvegardeRecu: (Boolean) -> Unit,
    private val onEffacementRecu: () -> Unit,
    private val onDemandeEtatInitialRecue: (String) -> Unit,
    private val onEtatInitialCompletRecu: (PaquetEtatInitialComplet) -> Unit
) {
    private var canal: RealtimeChannel? = null

    suspend fun connecter() {
        val nomCanal = "tableau_$tableauId"
        if (SupabaseManager.client.realtime.status.value != Realtime.Status.CONNECTED) {
            SupabaseManager.client.realtime.connect()
        }

        val nouveauCanal = SupabaseManager.client.channel(nomCanal) {
            broadcast {
                acknowledgeBroadcasts = false
                receiveOwnBroadcasts = false
            }
        }

        nouveauCanal.broadcastFlow<PaquetTraitDirect>(event = "trait_direct")
            .onEach { paquet ->
                if (paquet.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) { onPaquetRecu(paquet) }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux trait_direct", e) }
            .launchIn(scope)

        nouveauCanal.broadcastFlow<PaquetStatutSauvegarde>(event = "etat_sauvegarde")
            .onEach { statut ->
                if (statut.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) { onStatutSauvegardeRecu(statut.estAJour) }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux etat_sauvegarde", e) }
            .launchIn(scope)

        nouveauCanal.broadcastFlow<PaquetEffacementTableau>(event = "effacer_tableau")
            .onEach { paquet ->
                if (paquet.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) { onEffacementRecu() }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux effacer_tableau", e) }
            .launchIn(scope)

        nouveauCanal.broadcastFlow<PaquetDemandeEtatInitial>(event = "demande_etat_initial")
            .onEach { demande ->
                if (demande.demandeurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) { onDemandeEtatInitialRecue(demande.demandeurId) }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux demande_etat_initial", e) }
            .launchIn(scope)

        nouveauCanal.broadcastFlow<PaquetEtatInitialComplet>(event = "etat_initial_complet")
            .onEach { etat ->
                if (etat.expediteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) { onEtatInitialCompletRecu(etat) }
                }
            }
            .catch { e -> Log.e("RealtimeTableau", "Erreur flux etat_initial_complet", e) }
            .launchIn(scope)

        nouveauCanal.subscribe(blockUntilSubscribed = true)
        canal = nouveauCanal
        Log.i("RealtimeTableau", "CONNECTÉ au tableau '$nomTableau' (canal=$nomCanal)")

        demanderEtatInitial()
    }

    suspend fun envoyerPaquet(paquet: PaquetTraitDirect) {
        try {
            canal?.broadcast(event = "trait_direct", message = paquet)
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
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur envoi etat_initial_complet", e)
        }
    }

    suspend fun deconnecter() {
        canal?.unsubscribe()
        canal = null
    }
}