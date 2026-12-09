package com.uqac.android.dessincolabo.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.geometry.Offset
import kotlinx.serialization.Serializable
import java.util.UUID

const val LARGEUR_TABLEAU_FACTEUR = 2.0f
const val HAUTEUR_TABLEAU_FACTEUR = 1.5f

enum class ModeModificationElement {
    AUCUN,
    DEPLACER,
    REDIMENSIONNER
}

enum class OutilDessin(
    val libelle: String,
    val typeBdd: String,
    val aBesoinCouleur: Boolean,
    val aBesoinEpaisseur: Boolean
) {
    CRAYON("Crayon", "trait", aBesoinCouleur = true, aBesoinEpaisseur = true),
    RECTANGLE("Rectangle", "rectangle", aBesoinCouleur = true, aBesoinEpaisseur = true),
    CERCLE("Rond", "cercle", aBesoinCouleur = true, aBesoinEpaisseur = true),
    DEPLACER("Bouger", "deplacer", aBesoinCouleur = false, aBesoinEpaisseur = false),
    IMAGE("Image", "image", aBesoinCouleur = false, aBesoinEpaisseur = false),
    GOMME("Gomme", "gomme", aBesoinCouleur = false, aBesoinEpaisseur = false),
}

data class ElementDessine(
    val id: String = UUID.randomUUID().toString(),
    val typeElement: String, // "trait", "rectangle", "cercle", "image"
    val points: List<Offset>,
    val couleurHex: String,
    val epaisseur: Float,
    val urlImage: String? = null
)

data class ElementCollaborateurEnCours(
    val typeElement: String,
    val points: SnapshotStateList<Offset> = mutableStateListOf(),
    val couleurHex: String,
    val epaisseur: Float,
    val urlImage: String? = null
)

@Serializable
data class ElementInitialDto(
    val typeElement: String = "trait",
    val couleurHex: String = "#000000",
    val epaisseur: Float = 8f,
    val points: List<List<Float>>,
    val urlImage: String? = null
)

data class EtatCameraTableau(
    val zoom: Float = 1f,
    val decalage: Offset = Offset.Zero
) {
    val estModifie: Boolean get() = zoom != 1f || decalage != Offset.Zero
}

object OptionsOutilsTableau {
    val couleurs = listOf(
        "#000000", // Noir
        "#DC2626", // Rouge
        "#2563EB", // Bleu
        "#16A34A", // Vert
        "#D97706", // Orange
        "#7C3AED"  // Violet
    )
    val epaisseurs = listOf(4f, 8f, 16f, 26f)
}