package com.uqac.android.dessincolabo.ui.ecrans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uqac.android.dessincolabo.ui.viewmodel.AccueilViewModel

data class TableauApercu(
    val id: String,
    val nom: String,
    val derniereModif: String,
    val couleursUtilisateurs: List<Color>,
    val couleurTraitApercu: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranAccueil(
    viewModel: AccueilViewModel,
    onOuvrirTableau: (TableauApercu) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Mes Tableaux",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = viewModel::chargerTableaux) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualiser"
                        )
                    }
                    IconButton(onClick = viewModel::deconnecter) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Se déconnecter"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::ouvrirDialogueCreation,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nouveau tableau") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                viewModel.chargement -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                viewModel.tableaux.isEmpty() -> {
                    Text(
                        text = "Aucun tableau. Clique sur « Nouveau tableau » pour commencer.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(
                            top = 12.dp,
                            bottom = 88.dp,
                            start = 16.dp,
                            end = 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(viewModel.tableaux, key = { it.id }) { tableau ->
                            CarteTableau(
                                tableau = tableau,
                                onClick = { onOuvrirTableau(tableau) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (viewModel.afficherDialogueCreation) {
        AlertDialog(
            onDismissRequest = viewModel::fermerDialogueCreation,
            title = { Text("Nouveau tableau collaboratif") },
            text = {
                OutlinedTextField(
                    value = viewModel.nouveauNomTableau,
                    onValueChange = viewModel::onNomTableauChange,
                    label = { Text("Nom du tableau") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = viewModel.nouveauNomTableau.isNotBlank() && !viewModel.creationEnCours,
                    onClick = { viewModel.creerTableau(onOuvrirTableau) }
                ) {
                    Text(if (viewModel.creationEnCours) "Création..." else "Créer")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !viewModel.creationEnCours,
                    onClick = viewModel::fermerDialogueCreation
                ) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
fun CarteTableau(
    tableau: TableauApercu,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(Color(0xFFF8FAFC))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 20.dp.toPx()
                    for (x in 0..size.width.toInt() step step.toInt()) {
                        drawLine(
                            color = Color(0xFFE2E8F0),
                            start = Offset(x.toFloat(), 0f),
                            end = Offset(x.toFloat(), size.height),
                            strokeWidth = 1f
                        )
                    }
                    for (y in 0..size.height.toInt() step step.toInt()) {
                        drawLine(
                            color = Color(0xFFE2E8F0),
                            start = Offset(0f, y.toFloat()),
                            end = Offset(size.width, y.toFloat()),
                            strokeWidth = 1f
                        )
                    }

                    val path = Path().apply {
                        moveTo(size.width * 0.18f, size.height * 0.65f)
                        quadraticTo(
                            size.width * 0.42f, size.height * 0.15f,
                            size.width * 0.60f, size.height * 0.55f
                        )
                        quadraticTo(
                            size.width * 0.75f, size.height * 0.85f,
                            size.width * 0.85f, size.height * 0.30f
                        )
                    }
                    drawPath(
                        path = path,
                        color = tableau.couleurTraitApercu,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = tableau.nom,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = tableau.derniereModif,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(10.dp))

                GroupeAvatarsUtilisateurs(couleurs = tableau.couleursUtilisateurs)
            }
        }
    }
}

@Composable
fun GroupeAvatarsUtilisateurs(
    couleurs: List<Color>,
    maxVisibles: Int = 3
) {
    val visibles = couleurs.take(maxVisibles)
    val surplus = couleurs.size - maxVisibles

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-8).dp)
    ) {
        visibles.forEach { couleur ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(couleur)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Collaborateur",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        if (surplus > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Text(
                    text = "+$surplus",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}