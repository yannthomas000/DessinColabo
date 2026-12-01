package com.uqac.android.dessincolabo.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.uqac.android.dessincolabo.repository.AuthRepository
import com.uqac.android.dessincolabo.ui.ecrans.EcranTableau
import com.uqac.android.dessincolabo.ui.ecrans.EcranAccueil
import com.uqac.android.dessincolabo.ui.ecrans.EcranConnexion
import com.uqac.android.dessincolabo.ui.viewmodel.AccueilViewModel
import com.uqac.android.dessincolabo.ui.viewmodel.ConnexionViewModel
import com.uqac.android.dessincolabo.ui.viewmodel.TableauViewModel
import io.github.jan.supabase.auth.status.SessionStatus

object Destinations {
    const val CONNEXION = "connexion"
    const val ACCUEIL = "accueil"
    const val TABLEAU = "tableau/{tableauId}/{nomTableau}"

    fun creerRouteTableau(tableauId: String, nomTableau: String): String {
        return "tableau/$tableauId/${Uri.encode(nomTableau)}"
    }
}

@Composable
fun AppNavigation() {
    val authRepository = remember { AuthRepository() }
    val statutSession by authRepository.sessionStatus.collectAsState()
    val navController = rememberNavController()

    if (statutSession is SessionStatus.Initializing) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val destinationInitiale = if (statutSession is SessionStatus.Authenticated) {
        Destinations.ACCUEIL
    } else {
        Destinations.CONNEXION
    }

    // Redirection automatique si la session change (connexion / déconnexion)
    LaunchedEffect(statutSession) {
        when (statutSession) {
            is SessionStatus.Authenticated -> {
                if (navController.currentDestination?.route == Destinations.CONNEXION) {
                    navController.navigate(Destinations.ACCUEIL) {
                        popUpTo(Destinations.CONNEXION) { inclusive = true }
                    }
                }
            }
            is SessionStatus.NotAuthenticated -> {
                if (navController.currentDestination?.route != Destinations.CONNEXION) {
                    navController.navigate(Destinations.CONNEXION) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            else -> Unit
        }
    }

    NavHost(
        navController = navController,
        startDestination = destinationInitiale
    ) {
        composable(Destinations.CONNEXION) {
            val connexionViewModel: ConnexionViewModel = viewModel()
            EcranConnexion(
                viewModel = connexionViewModel,
                onConnexionReussie = {
                    navController.navigate(Destinations.ACCUEIL) {
                        popUpTo(Destinations.CONNEXION) { inclusive = true }
                    }
                }
            )
        }

        composable(Destinations.ACCUEIL) {
            val accueilViewModel: AccueilViewModel = viewModel()
            EcranAccueil(
                viewModel = accueilViewModel,
                onOuvrirTableau = { apercu ->
                    navController.navigate(
                        Destinations.creerRouteTableau(apercu.id, apercu.nom)
                    )
                }
            )
        }

        composable(
            route = Destinations.TABLEAU,
            arguments = listOf(
                navArgument("tableauId") { type = NavType.StringType },
                navArgument("nomTableau") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val tableauId = backStackEntry.arguments?.getString("tableauId") ?: return@composable
            val nomTableau = Uri.decode(backStackEntry.arguments?.getString("nomTableau") ?: "Tableau")

            val tableauViewModel: TableauViewModel = viewModel(
                factory = TableauViewModel.provideFactory(tableauId, nomTableau)
            )

            EcranTableau(
                viewModel = tableauViewModel,
                onRetour = { navController.popBackStack() }
            )
        }
    }
}