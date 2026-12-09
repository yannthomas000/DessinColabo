package com.uqac.android.dessincolabo.data

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ElementTableauBdd(
    val id: String? = null,
    @SerialName("tableau_id") val tableauId: String,
    @SerialName("auteur_id") val auteurId: String?,
    @SerialName("type_element") val typeElement: String,
    @EncodeDefault @SerialName("couleur_hex") val couleurHex: String = "#000000",
    @EncodeDefault val epaisseur: Float = 8.0f,
    @EncodeDefault @SerialName("z_index") val zIndex: Int = 0,
    val proprietes: ProprietesTraitBdd
)

@Serializable
data class ProprietesTraitBdd(
    val points: List<List<Float>> = emptyList(),
    @SerialName("url_image") val urlImage: String? = null
)

@Serializable
data class PaquetStatutSauvegarde(
    val auteurId: String,
    val estAJour: Boolean
)

@Serializable
data class TableauBdd(
    val id: String? = null,
    val nom: String,
    @SerialName("createur_id") val createurId: String? = null,
    @SerialName("couleur_apercu") val couleurApercu: String = "#4F46E5",
    @SerialName("modifie_le") val modifieLe: String? = null
)

@Serializable
data class ProfilUtilisateurBdd(
    val id: String,
    val email: String
)

@Serializable
data class CollaborateurTableauBdd(
    @SerialName("tableau_id") val tableauId: String,
    @SerialName("utilisateur_id") val utilisateurId: String,
    val role: String = "editeur"
)

@Serializable
data class PaquetEffacementTableau(
    val auteurId: String
)

@Serializable
data class PaquetDemandeEtatInitial(
    val demandeurId: String
)

@Serializable
data class PaquetEtatInitialComplet(
    val expediteurId: String,
    val estAJour: Boolean,
    val traits: List<List<List<Float>>> // Liste de traits -> Liste de points -> [x, y]
)

@Serializable
data class PaquetSuppressionElement(
    val auteurId: String,
    val elementId: String
)