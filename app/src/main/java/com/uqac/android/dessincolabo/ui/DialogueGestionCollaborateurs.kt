package com.uqac.android.dessincolabo.ui

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uqac.android.dessincolabo.data.CollaborateurTableauBdd
import com.uqac.android.dessincolabo.data.ProfilUtilisateurBdd
import com.uqac.android.dessincolabo.network.SupabaseManager
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.launch

@Composable
fun DialogueGestionCollaborateurs(
    tableauId: String,
    monUtilisateurId: String,
    onFermer: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tousLesProfils by remember { mutableStateOf<List<ProfilUtilisateurBdd>>(emptyList()) }
    val membresActuels = remember { mutableStateMapOf<String, String>() } // userId -> role
    var chargement by remember { mutableStateOf(true) }
    var actionEnCoursId by remember { mutableStateOf<String?>(null) }
    var messageErreur by remember { mutableStateOf<String?>(null) }

    // Charger tous les utilisateurs existants + les membres déjà présents sur ce tableau
    LaunchedEffect(tableauId) {
        chargement = true
        messageErreur = null
        try {
            val profils = SupabaseManager.client.from("profils")
                .select()
                .decodeList<ProfilUtilisateurBdd>()

            val collaborateurs = SupabaseManager.client.from("collaborateurs_tableau")
                .select {
                    filter { eq("tableau_id", tableauId) }
                }
                .decodeList<CollaborateurTableauBdd>()

            tousLesProfils = profils
            membresActuels.clear()
            collaborateurs.forEach { c ->
                membresActuels[c.utilisateurId] = c.role
            }
        } catch (e: Exception) {
            messageErreur = "Impossible de charger les utilisateurs."
            Log.e("Collaborateurs", "Erreur chargement profils/collaborateurs", e)
        } finally {
            chargement = false
        }
    }

    AlertDialog(
        onDismissRequest = onFermer,
        title = {
            Text(
                text = "Gérer les accès au tableau",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (chargement) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    messageErreur?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    if (tousLesProfils.isEmpty()) {
                        Text("Aucun autre utilisateur inscrit pour le moment.")
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(tousLesProfils, key = { it.id }) { profil ->
                                val roleExistant = membresActuels[profil.id]
                                val estDejaMembre = roleExistant != null
                                val estProprietaire = roleExistant == "proprietaire"
                                val estMoi = profil.id == monUtilisateurId

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (estMoi) "${profil.email} (Moi)" else profil.email,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when {
                                                    estProprietaire -> "Propriétaire"
                                                    estDejaMembre -> "Collaborateur"
                                                    else -> "Aucun accès"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        if (actionEnCoursId == profil.id) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else if (estProprietaire) {
                                            // Le propriétaire ne peut pas être retiré
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Propriétaire",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        } else if (estDejaMembre) {
                                            OutlinedButton(
                                                onClick = {
                                                    actionEnCoursId = profil.id
                                                    messageErreur = null
                                                    scope.launch {
                                                        try {
                                                            SupabaseManager.client.from("collaborateurs_tableau").delete {
                                                                filter {
                                                                    eq("tableau_id", tableauId)
                                                                    eq("utilisateur_id", profil.id)
                                                                }
                                                            }
                                                            membresActuels.remove(profil.id)
                                                        } catch (e: Exception) {
                                                            messageErreur = "Seul le propriétaire peut retirer un accès."
                                                            Log.e("Collaborateurs", "Erreur suppression membre", e)
                                                        } finally {
                                                            actionEnCoursId = null
                                                        }
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Retirer")
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = {
                                                    actionEnCoursId = profil.id
                                                    messageErreur = null
                                                    scope.launch {
                                                        try {
                                                            SupabaseManager.client.from("collaborateurs_tableau").insert(
                                                                CollaborateurTableauBdd(
                                                                    tableauId = tableauId,
                                                                    utilisateurId = profil.id,
                                                                    role = "editeur"
                                                                )
                                                            )
                                                            membresActuels[profil.id] = "editeur"
                                                        } catch (e: Exception) {
                                                            messageErreur = "Seul le propriétaire peut ajouter des membres."
                                                            Log.e("Collaborateurs", "Erreur ajout membre", e)
                                                        } finally {
                                                            actionEnCoursId = null
                                                        }
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Ajouter")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onFermer) {
                Text("Fermer")
            }
        }
    )
}