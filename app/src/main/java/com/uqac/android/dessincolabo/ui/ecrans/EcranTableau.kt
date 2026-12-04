package com.uqac.android.dessincolabo.ui.ecrans

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.uqac.android.dessincolabo.ui.DialogueGestionCollaborateurs
import com.uqac.android.dessincolabo.ui.viewmodel.OutilDessin
import com.uqac.android.dessincolabo.ui.viewmodel.TableauViewModel
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranTableau(
    viewModel: TableauViewModel,
    onRetour: () -> Unit
) {
    var panneauOutilsOuvert by remember { mutableStateOf(false) }

    // Intercepte le bouton/geste retour système Android si non enregistré
    BackHandler(enabled = !viewModel.estAJour) {
        viewModel.tenterRetour(onRetour)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = viewModel.nomTableau,
                            maxLines = 1,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = when {
                                            viewModel.erreurSauvegarde != null -> Color(0xFFDC2626)
                                            viewModel.estAJour -> Color(0xFF16A34A)
                                            else -> Color(0xFFD97706)
                                        },
                                        shape = CircleShape
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    viewModel.erreurSauvegarde != null -> viewModel.erreurSauvegarde!!
                                    viewModel.sauvegardeEnCours -> "Enregistrement..."
                                    viewModel.estAJour -> "À jour"
                                    else -> "Modifications non enregistrées"
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.tenterRetour(onRetour) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour à l'accueil"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::ouvrirDialogueCollaborateurs) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Ajouter des collaborateurs"
                        )
                    }

                    FilledTonalButton(
                        onClick = viewModel::sauvegarderTableauGlobal,
                        enabled = !viewModel.estAJour && !viewModel.sauvegardeEnCours,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        if (viewModel.sauvegardeEnCours) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            if (viewModel.estAJour) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = if (viewModel.estAJour) "À jour" else "Enregistrer",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    IconButton(onClick = viewModel::demanderEffacementTableau) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Effacer le tableau"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color.White)
        ) {
            val nombreElementsLocaux = viewModel.mesElements.size
            val nombrePointsEnCours = viewModel.pointsEnCours.size
            val versionElementsAutres = viewModel.elementsAutres.values.sumOf { it.points.size }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(viewModel.tableauId) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                panneauOutilsOuvert = false
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                if (w <= 0f || h <= 0f) return@detectDragGestures
                                val ratio = Offset(
                                    x = (offset.x / w).coerceIn(0f, 1f),
                                    y = (offset.y / h).coerceIn(0f, 1f)
                                )
                                viewModel.demarrerForme(ratio)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                if (w <= 0f || h <= 0f) return@detectDragGestures
                                val pos = change.position
                                val ratio = Offset(
                                    x = (pos.x / w).coerceIn(0f, 1f),
                                    y = (pos.y / h).coerceIn(0f, 1f)
                                )
                                viewModel.mettreAJourForme(ratio)
                            },
                            onDragEnd = { viewModel.terminerForme() },
                            onDragCancel = { viewModel.annulerFormeEnCours() }
                        )
                    }
            ) {
                @Suppress("UNUSED_EXPRESSION")
                nombreElementsLocaux + nombrePointsEnCours + versionElementsAutres

                // 1. Éléments des autres collaborateurs
                viewModel.elementsAutres.values.forEach { elCollab ->
                    dessinerElementNormalise(
                        typeElement = elCollab.typeElement,
                        ratios = elCollab.points,
                        couleur = convertirHexEnCouleur(elCollab.couleurHex),
                        epaisseur = elCollab.epaisseur
                    )
                }

                // 2. Mes éléments terminés
                viewModel.mesElements.forEach { el ->
                    dessinerElementNormalise(
                        typeElement = el.typeElement,
                        ratios = el.points,
                        couleur = convertirHexEnCouleur(el.couleurHex),
                        epaisseur = el.epaisseur
                    )
                }

                // 3. Ma forme en cours de tracé (aperçu en direct sous le doigt)
                dessinerElementNormalise(
                    typeElement = viewModel.outilSelectionne.typeBdd,
                    ratios = viewModel.pointsEnCours,
                    couleur = convertirHexEnCouleur(viewModel.couleurSelectionneeHex),
                    epaisseur = viewModel.epaisseurSelectionnee
                )
            }

            // Panneau d'outils flottant en bas à droite
            PanneauOutilsFlottant(
                estOuvert = panneauOutilsOuvert,
                onBasculerOuverture = { panneauOutilsOuvert = !panneauOutilsOuvert },
                outilSelectionne = viewModel.outilSelectionne,
                onSelectionnerOutil = { outil ->
                    viewModel.selectionnerOutil(outil)
                    if (!outil.aBesoinCouleur && !outil.aBesoinEpaisseur) {
                        panneauOutilsOuvert = false
                    }
                },
                couleursDisponibles = viewModel.couleursDisponibles,
                couleurSelectionneeHex = viewModel.couleurSelectionneeHex,
                onSelectionnerCouleur = viewModel::selectionnerCouleur,
                epaisseursDisponibles = viewModel.epaisseursDisponibles,
                epaisseurSelectionnee = viewModel.epaisseurSelectionnee,
                onSelectionnerEpaisseur = viewModel::selectionnerEpaisseur,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }

    // 1. Dialogue collaborateurs
    if (viewModel.afficherDialogueCollaborateurs) {
        DialogueGestionCollaborateurs(
            viewModel = viewModel,
            onFermer = viewModel::fermerDialogueCollaborateurs
        )
    }

    // 2. Dialogue de confirmation avant de vider le tableau
    if (viewModel.afficherConfirmationEffacement) {
        AlertDialog(
            onDismissRequest = viewModel::annulerEffacementTableau,
            title = { Text("Effacer le contenu du tableau ?") },
            text = {
                Text("Tous les éléments affichés sur le tableau seront supprimés pour tous les collaborateurs connectés. Vous devrez enregistrer pour appliquer ce changement en base de données.")
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmerEffacementTableau,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Effacer")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::annulerEffacementTableau) {
                    Text("Annuler")
                }
            }
        )
    }

    // 3. Dialogue de confirmation avant de quitter sans sauvegarder
    if (viewModel.afficherConfirmationQuitter) {
        AlertDialog(
            onDismissRequest = {
                if (!viewModel.sauvegardeEnCours) viewModel.annulerQuitter()
            },
            title = { Text("Modifications non enregistrées") },
            text = {
                Text("Ce tableau contient des modifications non enregistrées. Voulez-vous enregistrer avant de quitter ?")
            },
            confirmButton = {
                Button(
                    enabled = !viewModel.sauvegardeEnCours,
                    onClick = { viewModel.sauvegarderEtQuitter(onRetour) }
                ) {
                    Text(if (viewModel.sauvegardeEnCours) "Enregistrement..." else "Enregistrer et quitter")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        enabled = !viewModel.sauvegardeEnCours,
                        onClick = viewModel::annulerQuitter
                    ) {
                        Text("Annuler")
                    }
                    TextButton(
                        enabled = !viewModel.sauvegardeEnCours,
                        onClick = { viewModel.confirmerQuitterSansSauvegarder(onRetour) },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Quitter")
                    }
                }
            }
        )
    }
}

@Composable
private fun PanneauOutilsFlottant(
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
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .widthIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Outil",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutilDessin.entries.forEach { outil ->
                            val estActif = outil == outilSelectionne
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (estActif) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent
                                    )
                                    .clickable { onSelectionnerOutil(outil) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(26.dp),
                                    contentAlignment = Alignment.Center
                                ) {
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
                                    fontWeight = if (estActif) FontWeight.Bold else FontWeight.Normal,
                                    color = if (estActif) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = outilSelectionne.aBesoinEpaisseur) {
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
                                                .background(
                                                    if (outilSelectionne.aBesoinCouleur)
                                                        convertirHexEnCouleur(couleurSelectionneeHex)
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = outilSelectionne.aBesoinCouleur) {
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
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Fermer les outils"
                )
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
private fun IconeOutil(outil: OutilDessin, teinte: Color) {
    when (outil) {
        OutilDessin.CRAYON -> Icon(
            imageVector = Icons.Default.Create,
            contentDescription = outil.libelle,
            tint = teinte
        )
        OutilDessin.RECTANGLE -> Canvas(modifier = Modifier.size(20.dp)) {
            drawRect(
                color = teinte,
                style = Stroke(width = 2.2.dp.toPx())
            )
        }
        OutilDessin.CERCLE -> Canvas(modifier = Modifier.size(20.dp)) {
            drawCircle(
                color = teinte,
                style = Stroke(width = 2.2.dp.toPx())
            )
        }
        OutilDessin.GOMME -> Icon(
            imageVector = Icons.Default.AutoFixNormal,
            contentDescription = outil.libelle,
            tint = teinte
        )
        OutilDessin.IMAGE -> Icon(
            imageVector = Icons.Default.AddPhotoAlternate,
            contentDescription = outil.libelle,
            tint = teinte
        )
    }
}

private fun convertirHexEnCouleur(hex: String): Color {
    return try {
        Color(hex.toColorInt())
    } catch (_: Exception) {
        Color.Black
    }
}

private fun DrawScope.dessinerElementNormalise(
    typeElement: String,
    ratios: List<Offset>,
    couleur: Color,
    epaisseur: Float
) {
    if (ratios.isEmpty() || size.width <= 0f || size.height <= 0f) return

    when (typeElement) {
        "rectangle", "cercle" -> {
            if (ratios.size < 2) return
            val p1 = Offset(ratios[0].x * size.width, ratios[0].y * size.height)
            val p2 = Offset(ratios[1].x * size.width, ratios[1].y * size.height)

            val gauche = minOf(p1.x, p2.x)
            val haut = minOf(p1.y, p2.y)
            val largeur = abs(p2.x - p1.x)
            val hauteur = abs(p2.y - p1.y)

            if (typeElement == "rectangle") {
                drawRect(
                    color = couleur,
                    topLeft = Offset(gauche, haut),
                    size = Size(largeur, hauteur),
                    style = Stroke(width = epaisseur, join = StrokeJoin.Round)
                )
            } else {
                drawOval(
                    color = couleur,
                    topLeft = Offset(gauche, haut),
                    size = Size(largeur, hauteur),
                    style = Stroke(width = epaisseur)
                )
            }
        }
        else -> {
            dessinerTraitLisseNormalise(ratios, couleur, epaisseur)
        }
    }
}

private fun DrawScope.dessinerTraitLisseNormalise(
    ratios: List<Offset>,
    couleur: Color,
    epaisseur: Float
) {
    if (ratios.isEmpty() || size.width <= 0f || size.height <= 0f) return

    val points = ratios.map { Offset(it.x * size.width, it.y * size.height) }

    if (points.size == 1) {
        drawCircle(
            color = couleur,
            radius = epaisseur / 2f,
            center = points[0]
        )
        return
    }

    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val midX = (prev.x + curr.x) / 2f
            val midY = (prev.y + curr.y) / 2f
            quadraticTo(prev.x, prev.y, midX, midY)
        }
        lineTo(points.last().x, points.last().y)
    }

    drawPath(
        path = path,
        color = couleur,
        style = Stroke(
            width = epaisseur,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}