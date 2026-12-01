package com.uqac.android.dessincolabo.network

import android.util.Log
import com.uqac.android.dessincolabo.data.PaquetStatutSauvegarde
import com.uqac.android.dessincolabo.data.PaquetTraitDirect
import com.uqac.android.dessincolabo.network.SupabaseManager
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext

class GestionnaireRealtime(
    private val tableauId: String,
    private val nomTableau: String,
    private val monUtilisateurId: String,
    private val scope: CoroutineScope,
    private val onPaquetRecu: (PaquetTraitDirect) -> Unit,
    private val onStatutSauvegardeRecu: (Boolean) -> Unit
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

        // 1. Écoute des traits en direct
        nouveauCanal.broadcastFlow<PaquetTraitDirect>(event = "trait_direct")
            .onEach { paquet ->
                if (paquet.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onPaquetRecu(paquet)
                    }
                }
            }
            .launchIn(scope)

        // 2. Écoute du statut de sauvegarde globale ("À jour" / "Non enregistré")
        nouveauCanal.broadcastFlow<PaquetStatutSauvegarde>(event = "etat_sauvegarde")
            .onEach { statut ->
                if (statut.auteurId != monUtilisateurId) {
                    withContext(Dispatchers.Main) {
                        onStatutSauvegardeRecu(statut.estAJour)
                    }
                }
            }
            .launchIn(scope)

        nouveauCanal.subscribe()
        canal = nouveauCanal
        Log.i("RealtimeTableau", "CONNECTÉ au tableau '$nomTableau' (canal=$nomCanal)")
    }

    suspend fun envoyerPaquet(paquet: PaquetTraitDirect) {
        canal?.broadcast(event = "trait_direct", message = paquet)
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

    suspend fun deconnecter() {
        canal?.unsubscribe()
        canal = null
    }
}