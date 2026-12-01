package com.uqac.android.dessincolabo.ui.ecrans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.uqac.android.dessincolabo.ui.viewmodel.ConnexionViewModel

@Composable
fun EcranConnexion(
    viewModel: ConnexionViewModel,
    onConnexionReussie: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (viewModel.estEnModeInscription) "Créer un compte" else "Tableau Collaboratif",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(32.dp))

        OutlinedTextField(
            value = viewModel.email,
            onValueChange = viewModel::onEmailChange,
            label = { Text("Adresse courriel") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = viewModel.motDePasse,
            onValueChange = viewModel::onMotDePasseChange,
            label = { Text("Mot de passe") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        viewModel.messageErreur?.let { erreur ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = erreur,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = { viewModel.soumettre(onConnexionReussie) },
            enabled = !viewModel.chargement && viewModel.email.isNotBlank() && viewModel.motDePasse.length >= 6,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            if (viewModel.chargement) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text(if (viewModel.estEnModeInscription) "S'inscrire" else "Se connecter")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        TextButton(onClick = viewModel::basculerModeInscription) {
            Text(
                if (viewModel.estEnModeInscription) "Déjà un compte ? Se connecter"
                else "Pas encore de compte ? S'inscrire"
            )
        }
    }
}