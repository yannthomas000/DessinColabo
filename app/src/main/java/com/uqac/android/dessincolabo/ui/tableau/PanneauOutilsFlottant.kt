package com.uqac.android.dessincolabo.ui.tableau

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.AutoFixNormal

import com.uqac.android.dessincolabo.data.OutilDessin

@Composable
fun PanneauOutilsFlottant(
    estOuvert: Boolean,
    onBasculerOuverture: () -> Unit,
    outilSelectionne: OutilDessin,
    onSelectionnerOutil: (OutilDessin) -> Unit,
    couleursDisponibles: List<String>,
    couleurSelectionneeHex: String,
    onSelectionnerCouleur: (String) -> Unit,
    epaisseursDisponibles: List<Float>,
    epaisseurSelectionnee: Float,
    onSelectionnerEpaisseur: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        AnimatedVisibility(
            visible = estOuvert,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .width(300.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SelecteurOutils(
                        outilSelectionne = outilSelectionne,
                        onSelectionnerOutil = onSelectionnerOutil
                    )

                    AnimatedVisibility(visible = outilSelectionne.aBesoinEpaisseur) {
                        SelecteurEpaisseur(
                            epaisseursDisponibles = epaisseursDisponibles,
                            epaisseurSelectionnee = epaisseurSelectionnee,
                            couleurActive = if (outilSelectionne.aBesoinCouleur) {
                                convertirHexEnCouleur(couleurSelectionneeHex)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            onSelectionnerEpaisseur = onSelectionnerEpaisseur
                        )
                    }

                    AnimatedVisibility(visible = outilSelectionne.aBesoinCouleur) {
                        SelecteurCouleur(
                            couleursDisponibles = couleursDisponibles,
                            couleurSelectionneeHex = couleurSelectionneeHex,
                            onSelectionnerCouleur = onSelectionnerCouleur
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onBasculerOuverture,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(60.dp)
        ) {
            if (estOuvert) {
                Icon(imageVector = Icons.Default.Close, contentDescription = "Fermer les outils")
            } else {
                Box(contentAlignment = Alignment.Center) {
                    IconeOutil(
                        outil = outilSelectionne,
                        teinte = MaterialTheme.colorScheme.onPrimary
                    )
                    if (outilSelectionne.aBesoinCouleur) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 6.dp, y = 6.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(convertirHexEnCouleur(couleurSelectionneeHex))
                                .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelecteurOutils(
    outilSelectionne: OutilDessin,
    onSelectionnerOutil: (OutilDessin) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Outil",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutilDessin.entries.forEach { outil ->
                val estActif = outil == outilSelectionne
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (estActif) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { onSelectionnerOutil(outil) }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                ) {
                    Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        IconeOutil(
                            outil = outil,
                            teinte = if (estActif) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = outil.libelle,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (estActif) FontWeight.Bold else FontWeight.Normal,
                        color = if (estActif) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SelecteurEpaisseur(
    epaisseursDisponibles: List<Float>,
    epaisseurSelectionnee: Float,
    couleurActive: Color,
    onSelectionnerEpaisseur: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = "Épaisseur",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            epaisseursDisponibles.forEach { epaisseur ->
                val estChoisie = epaisseur == epaisseurSelectionnee
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (estChoisie) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                        .border(
                            width = if (estChoisie) 2.dp else 0.dp,
                            color = if (estChoisie) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = CircleShape
                        )
                        .clickable { onSelectionnerEpaisseur(epaisseur) }
                ) {
                    val taillePoint = (epaisseur / 1.3f).coerceIn(4f, 22f).dp
                    Box(
                        modifier = Modifier
                            .size(taillePoint)
                            .clip(CircleShape)
                            .background(couleurActive)
                    )
                }
            }
        }
    }
}

@Composable
private fun SelecteurCouleur(
    couleursDisponibles: List<String>,
    couleurSelectionneeHex: String,
    onSelectionnerCouleur: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = "Couleur",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            couleursDisponibles.forEach { hex ->
                val estChoisie = hex.equals(couleurSelectionneeHex, ignoreCase = true)
                val couleur = convertirHexEnCouleur(hex)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(couleur)
                        .border(
                            width = if (estChoisie) 3.dp else 1.dp,
                            color = if (estChoisie) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                        .clickable { onSelectionnerCouleur(hex) }
                ) {
                    if (estChoisie) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IconeOutil(outil: OutilDessin, teinte: Color) {
    when (outil) {
        OutilDessin.CRAYON -> Icon(
            imageVector = Icons.Default.Create,
            contentDescription = outil.libelle,
            tint = teinte
        )
        OutilDessin.RECTANGLE -> Canvas(modifier = Modifier.size(20.dp)) {
            drawRect(color = teinte, style = Stroke(width = 2.2.dp.toPx()))
        }
        OutilDessin.CERCLE -> Canvas(modifier = Modifier.size(20.dp)) {
            drawCircle(color = teinte, style = Stroke(width = 2.2.dp.toPx()))
        }
        OutilDessin.DEPLACER -> Icon(
            imageVector = Icons.Default.OpenWith,
            contentDescription = outil.libelle,
            tint = teinte
        )
        OutilDessin.IMAGE -> Canvas(modifier = Modifier.size(20.dp)) {
            val stroke = 2.dp.toPx()
            drawRoundRect(
                color = teinte,
                cornerRadius = CornerRadius(3.dp.toPx()),
                style = Stroke(width = stroke)
            )
            drawCircle(
                color = teinte,
                radius = 2.2.dp.toPx(),
                center = Offset(size.width * 0.32f, size.height * 0.35f)
            )
            val montagne = Path().apply {
                moveTo(size.width * 0.15f, size.height * 0.8f)
                lineTo(size.width * 0.45f, size.height * 0.5f)
                lineTo(size.width * 0.65f, size.height * 0.7f)
                lineTo(size.width * 0.8f, size.height * 0.55f)
                lineTo(size.width * 0.9f, size.height * 0.8f)
            }
            drawPath(
                path = montagne,
                color = teinte,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        OutilDessin.GOMME -> Icon(
            imageVector = Icons.Default.AutoFixNormal,
            contentDescription = outil.libelle,
            tint = teinte
        )
    }
}