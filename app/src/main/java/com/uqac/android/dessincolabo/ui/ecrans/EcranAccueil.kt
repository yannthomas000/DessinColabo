package com.uqac.android.dessincolabo.ui.ecrans

import android.util.Log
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
import androidx.compose.runtime.*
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
import androidx.core.graphics.toColorInt
import com.uqac.android.dessincolabo.data.TableauBdd
import com.uqac.android.dessincolabo.network.SupabaseManager
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.launch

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
    onDeconnexion: () -> Unit,
    onOuvrirTableau: (TableauApercu) -> Unit
) {
    val scope = rememberCoroutineScope()
    val tableaux = remember { mutableStateListOf<TableauApercu>() }
    var chargement by remember { mutableStateOf(true) }
    var afficherDialogueCreation by remember { mutableStateOf(false) }
    var nouveauNomTableau by remember { mutableStateOf("") }
    var creationEnCours by remember { mutableStateOf(false) }

    fun chargerTableaux() {
        chargement = true
        scope.launch {
            try {
                val resultats = SupabaseManager.client.from("tableaux")
                    .select {
                        order("modifie_le", Order.DESCENDING)
                    }
                    .decodeList<TableauBdd>()

                tableaux.clear()
                resultats.forEach { t ->
                    val idValide = t.id ?: return@forEach
                    val couleur = try {
                        Color(t.couleurApercu.toColorInt())
                    } catch (_: Exception) {
                        Color(0xFF4F46E5)
                    }
                    tableaux.add(
                        TableauApercu(
                            id = idValide,
                            nom = t.nom,
                            derniereModif = t.modifieLe?.take(10) ?: "Récent",
                            couleursUtilisateurs = listOf(couleur),
                            couleurTraitApercu = couleur
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("EcranAccueil", "Erreur chargement des tableaux", e)
            } finally {
                chargement = false
            }
        }
    }

    LaunchedEffect(Unit) {
        chargerTableaux()
    }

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
                    IconButton(onClick = { chargerTableaux() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualiser"
                        )
                    }
                    IconButton(onClick = onDeconnexion) {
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
                onClick = {
                    nouveauNomTableau = ""
                    afficherDialogueCreation = true
                },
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
                chargement -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                tableaux.isEmpty() -> {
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
                        items(tableaux, key = { it.id }) { tableau ->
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

    // Boîte de dialogue pour créer un vrai tableau dans PostgreSQL
    if (afficherDialogueCreation) {
        AlertDialog(
            onDismissRequest = { if (!creationEnCours) afficherDialogueCreation = false },
            title = { Text("Nouveau tableau collaboratif") },
            text = {
                OutlinedTextField(
                    value = nouveauNomTableau,
                    onValueChange = { nouveauNomTableau = it },
                    label = { Text("Nom du tableau") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = nouveauNomTableau.isNotBlank() && !creationEnCours,
                    onClick = {
                        creationEnCours = true
                        scope.launch {
                            try {
                                val cree = SupabaseManager.client.from("tableaux")
                                    .insert(TableauBdd(nom = nouveauNomTableau.trim())) {
                                        select()
                                    }
                                    .decodeSingle<TableauBdd>()

                                afficherDialogueCreation = false
                                chargerTableaux()

                                // Ouvre directement le tableau fraîchement créé
                                cree.id?.let { uuid ->
                                    onOuvrirTableau(
                                        TableauApercu(
                                            id = uuid,
                                            nom = cree.nom,
                                            derniereModif = "À l'instant",
                                            couleursUtilisateurs = listOf(Color(0xFF4F46E5)),
                                            couleurTraitApercu = Color(0xFF4F46E5)
                                        )
                                    )
                                }
                            } catch (e: Exception) {
                                Log.e("EcranAccueil", "Erreur création tableau", e)
                            } finally {
                                creationEnCours = false
                            }
                        }
                    }
                ) {
                    Text(if (creationEnCours) "Création..." else "Créer")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !creationEnCours,
                    onClick = { afficherDialogueCreation = false }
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
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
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