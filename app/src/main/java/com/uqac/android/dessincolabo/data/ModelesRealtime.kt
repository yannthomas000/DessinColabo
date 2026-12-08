package com.uqac.android.dessincolabo.data

import kotlinx.serialization.Serializable

@Serializable
data class PaquetTraitDirect(
    val traitId: String,
    val auteurId: String,
    val typeElement: String = "trait", // "trait", "rectangle", "cercle", "image"
    val couleurHex: String = "#000000",
    val epaisseur: Float = 8f,
    val points: List<List<Float>> = emptyList(),
    val urlImage: String? = null,
    val estTermine: Boolean = false
)