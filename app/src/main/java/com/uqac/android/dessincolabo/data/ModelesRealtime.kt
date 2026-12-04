package com.uqac.android.dessincolabo.data

import kotlinx.serialization.Serializable

@Serializable
data class PaquetTraitDirect(
    val traitId: String,
    val auteurId: String,
    val typeElement: String = "trait", // "trait", "rectangle" ou "cercle"
    val couleurHex: String,
    val epaisseur: Float,
    val points: List<List<Float>>,
    val estTermine: Boolean = false
)