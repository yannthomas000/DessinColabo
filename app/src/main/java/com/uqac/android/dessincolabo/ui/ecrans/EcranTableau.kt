package com.uqac.android.dessincolabo.ui.ecrans

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize

import com.uqac.android.dessincolabo.ui.viewmodel.TableauViewModel
import com.uqac.android.dessincolabo.ui.DialogueGestionCollaborateurs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranTableau(
    viewModel: TableauViewModel,
    onRetour: () -> Unit
) {
    var tailleCanvas by remember { mutableStateOf(Size.Zero) }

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
                    IconButton(onClick = onRetour) {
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

                    IconButton(onClick = viewModel::effacerTableau) {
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
            val nombreTraitsLocaux = viewModel.mesTraits.size
            val nombrePointsEnCours = viewModel.traitEnCours.size
            val versionTraitsAutres = viewModel.traitsAutres.values.sumOf { it.size }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { nouvelleTaille ->
                        tailleCanvas = nouvelleTaille.toSize()
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                if (tailleCanvas.width <= 0f || tailleCanvas.height <= 0f) return@detectDragGestures
                                val ratio = Offset(
                                    x = (offset.x / tailleCanvas.width).coerceIn(0f, 1f),
                                    y = (offset.y / tailleCanvas.height).coerceIn(0f, 1f)
                                )
                                viewModel.demarrerTrait(ratio)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                if (tailleCanvas.width <= 0f || tailleCanvas.height <= 0f) return@detectDragGestures
                                val pos = change.position
                                val ratio = Offset(
                                    x = (pos.x / tailleCanvas.width).coerceIn(0f, 1f),
                                    y = (pos.y / tailleCanvas.height).coerceIn(0f, 1f)
                                )
                                viewModel.ajouterPointTrait(ratio)
                            },
                            onDragEnd = { viewModel.terminerTrait() },
                            onDragCancel = { viewModel.annulerTraitEnCours() }
                        )
                    }
            ) {
                @Suppress("UNUSED_EXPRESSION")
                nombreTraitsLocaux + nombrePointsEnCours + versionTraitsAutres

                viewModel.traitsAutres.values.forEach { ratios ->
                    dessinerTraitLisseNormalise(ratios, Color.Black, 8f)
                }
                viewModel.mesTraits.forEach { ratios ->
                    dessinerTraitLisseNormalise(ratios, Color.Black, 8f)
                }
                dessinerTraitLisseNormalise(viewModel.traitEnCours, Color.Black, 8f)
            }
        }
    }

    if (viewModel.afficherDialogueCollaborateurs) {
        DialogueGestionCollaborateurs(
            viewModel = viewModel,
            onFermer = viewModel::fermerDialogueCollaborateurs
        )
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