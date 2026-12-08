package com.uqac.android.dessincolabo.repository

import com.uqac.android.dessincolabo.data.CollaborateurTableauBdd
import com.uqac.android.dessincolabo.data.ElementTableauBdd
import com.uqac.android.dessincolabo.data.ProfilUtilisateurBdd
import com.uqac.android.dessincolabo.data.TableauBdd
import com.uqac.android.dessincolabo.network.SupabaseManager
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import java.util.UUID

class TableauRepository {
    private val client = SupabaseManager.client

    suspend fun recupererTableaux(): List<TableauBdd> {
        return client.from("tableaux")
            .select {
                order("modifie_le", Order.DESCENDING)
            }
            .decodeList<TableauBdd>()
    }

    suspend fun creerTableau(nom: String): TableauBdd {
        return client.from("tableaux")
            .insert(TableauBdd(nom = nom.trim())) {
                select()
            }
            .decodeSingle<TableauBdd>()
    }

    suspend fun recupererElementsTableau(tableauId: String): List<ElementTableauBdd> {
        return client.from("elements_tableau")
            .select {
                filter { eq("tableau_id", tableauId) }
                order("z_index", Order.ASCENDING)
            }
            .decodeList<ElementTableauBdd>()
    }

    suspend fun sauvegarderElementsTableau(tableauId: String, lignesBdd: List<ElementTableauBdd>) {
        client.from("elements_tableau").delete {
            filter { eq("tableau_id", tableauId) }
        }
        if (lignesBdd.isNotEmpty()) {
            client.from("elements_tableau").insert(lignesBdd)
        }
    }

    suspend fun recupererTousLesProfils(): List<ProfilUtilisateurBdd> {
        return client.from("profils")
            .select()
            .decodeList<ProfilUtilisateurBdd>()
    }

    suspend fun recupererCollaborateurs(tableauId: String): List<CollaborateurTableauBdd> {
        return client.from("collaborateurs_tableau")
            .select {
                filter { eq("tableau_id", tableauId) }
            }
            .decodeList<CollaborateurTableauBdd>()
    }

    suspend fun ajouterCollaborateur(tableauId: String, utilisateurId: String, role: String = "editeur") {
        client.from("collaborateurs_tableau").insert(
            CollaborateurTableauBdd(
                tableauId = tableauId,
                utilisateurId = utilisateurId,
                role = role
            )
        )
    }

    suspend fun retirerCollaborateur(tableauId: String, utilisateurId: String) {
        client.from("collaborateurs_tableau").delete {
            filter {
                eq("tableau_id", tableauId)
                eq("utilisateur_id", utilisateurId)
            }
        }
    }

    suspend fun televerserImage(tableauId: String, octetsImage: ByteArray): String {
        val cheminFichier = "$tableauId/${UUID.randomUUID()}.jpg"
        val bucket = client.storage.from("images_tableaux")
        bucket.upload(cheminFichier, octetsImage) {
            upsert = true
        }
        return bucket.publicUrl(cheminFichier)
    }
}