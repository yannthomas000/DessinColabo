package com.uqac.android.dessincolabo.ui.tableau

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun BadgeImportImage(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
            Text(
                text = "Importation de l'image...",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun DialogueConfirmationEffacement(
    onConfirmer: () -> Unit,
    onAnnuler: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onAnnuler,
        title = { Text("Effacer le contenu du tableau ?") },
        text = {
            Text("Tous les éléments affichés sur le tableau seront supprimés pour tous les collaborateurs connectés. Vous devrez enregistrer pour appliquer ce changement en base de données.")
        },
        confirmButton = {
            Button(
                onClick = onConfirmer,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Effacer")
            }
        },
        dismissButton = {
            TextButton(onClick = onAnnuler) {
                Text("Annuler")
            }
        }
    )
}

@Composable
fun DialogueConfirmationQuitter(
    sauvegardeEnCours: Boolean,
    onSauvegarderEtQuitter: () -> Unit,
    onQuitterSansSauvegarder: () -> Unit,
    onAnnuler: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!sauvegardeEnCours) onAnnuler() },
        title = { Text("Modifications non enregistrées") },
        text = {
            Text("Ce tableau contient des modifications non enregistrées. Voulez-vous enregistrer avant de quitter ?")
        },
        confirmButton = {
            Button(
                enabled = !sauvegardeEnCours,
                onClick = onSauvegarderEtQuitter
            ) {
                Text(if (sauvegardeEnCours) "Enregistrement..." else "Enregistrer et quitter")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !sauvegardeEnCours, onClick = onAnnuler) {
                    Text("Annuler")
                }
                TextButton(
                    enabled = !sauvegardeEnCours,
                    onClick = onQuitterSansSauvegarder,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Quitter")
                }
            }
        }
    )
}