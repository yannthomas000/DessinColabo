package com.uqac.android.dessincolabo.ui.ecrans

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.uqac.android.dessincolabo.ui.DialogueGestionCollaborateurs
import com.uqac.android.dessincolabo.ui.tableau.BadgeImportImage
import com.uqac.android.dessincolabo.ui.tableau.DialogueConfirmationEffacement
import com.uqac.android.dessincolabo.ui.tableau.DialogueConfirmationQuitter

import com.uqac.android.dessincolabo.data.EtatCameraTableau
import com.uqac.android.dessincolabo.data.OptionsOutilsTableau
import com.uqac.android.dessincolabo.data.OutilDessin

import com.uqac.android.dessincolabo.ui.tableau.PanneauOutilsFlottant
import com.uqac.android.dessincolabo.ui.tableau.TableauCanvas
import com.uqac.android.dessincolabo.ui.viewmodel.TableauViewModel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranTableau(
    viewModel: TableauViewModel,
    onRetour: () -> Unit
) {
    var panneauOutilsOuvert by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(EtatCameraTableau()) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler(enabled = !viewModel.estAJour) {
        viewModel.tenterRetour(onRetour)
    }

    var afficherIndicationOutil by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.outilSelectionne) {
        if (viewModel.outilSelectionne == OutilDessin.DEPLACER) {
            afficherIndicationOutil = true
            delay(3000L)
            afficherIndicationOutil = false
        } else {
            afficherIndicationOutil = false
        }
    }

    LaunchedEffect(viewModel.outilSelectionne) {
        if (viewModel.outilSelectionne == OutilDessin.DEPLACER || viewModel.outilSelectionne == OutilDessin.GOMME) {
            afficherIndicationOutil = true
            delay(3000L)
            afficherIndicationOutil = false
        } else {
            afficherIndicationOutil = false
        }
    }

    val lanceurGalerie = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.demarrerChargementImage()
        scope.launch(Dispatchers.IO) {
            val octets = try {
                context.contentResolver.openInputStream(uri)?.use { flux ->
                    val bitmap = BitmapFactory.decodeStream(flux) ?: return@use null
                    ByteArrayOutputStream().also { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    }.toByteArray()
                }
            } catch (_: Exception) {
                null
            }
            withContext(Dispatchers.Main) {
                if (octets != null) viewModel.importerImageSurTableau(octets)
                else viewModel.annulerChargementImage()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBarTableau(
                nomTableau = viewModel.nomTableau,
                estAJour = viewModel.estAJour,
                sauvegardeEnCours = viewModel.sauvegardeEnCours,
                erreurSauvegarde = viewModel.erreurSauvegarde,
                onRetour = { viewModel.tenterRetour(onRetour) },
                onOuvrirCollaborateurs = viewModel::ouvrirDialogueCollaborateurs,
                onSauvegarder = viewModel::sauvegarderTableauGlobal,
                onDemanderEffacement = viewModel::demanderEffacementTableau
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF1F5F9))
                .clipToBounds()
        ) {
            TableauCanvas(
                cleGestes = viewModel.tableauId,
                camera = camera,
                onChangerCamera = { camera = it },
                onDebutGeste = { ratio ->
                    panneauOutilsOuvert = false
                    viewModel.demarrerForme(ratio)
                },
                onMouvementGeste = viewModel::mettreAJourForme,
                onFinGeste = viewModel::terminerForme,
                onAnnulerGeste = viewModel::annulerFormeEnCours,
                elementsAutres = viewModel.elementsAutres,
                mesElements = viewModel.mesElements,
                pointsEnCours = viewModel.pointsEnCours,
                outilActif = viewModel.outilSelectionne,
                couleurActuelleHex = viewModel.couleurSelectionneeHex,
                epaisseurActuelle = viewModel.epaisseurSelectionnee,
                indexElementActif = viewModel.indexElementActif
            )

            if (camera.estModifie) {
                Surface(
                    onClick = { camera = EtatCameraTableau() },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "${(camera.zoom * 100).toInt()}% • Recentrer",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (afficherIndicationOutil && (viewModel.outilSelectionne == OutilDessin.DEPLACER || viewModel.outilSelectionne == OutilDessin.GOMME)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = if (viewModel.outilSelectionne == OutilDessin.GOMME) {
                            "Touchez ou glissez sur une forme, un trait ou une image pour l'effacer"
                        } else {
                            "Glissez une image pour la déplacer • Tirez le rond en bas à droite pour redimensionner"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (viewModel.importImageEnCours) {
                BadgeImportImage(modifier = Modifier.align(Alignment.Center))
            }

            PanneauOutilsFlottant(
                estOuvert = panneauOutilsOuvert,
                onBasculerOuverture = { panneauOutilsOuvert = !panneauOutilsOuvert },
                outilSelectionne = viewModel.outilSelectionne,
                onSelectionnerOutil = { outil ->
                    if (outil == OutilDessin.IMAGE) {
                        panneauOutilsOuvert = false
                        lanceurGalerie.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    } else {
                        viewModel.selectionnerOutil(outil)
                        if (!outil.aBesoinCouleur && !outil.aBesoinEpaisseur) {
                            panneauOutilsOuvert = false
                        }
                    }
                },
                couleursDisponibles = OptionsOutilsTableau.couleurs,
                couleurSelectionneeHex = viewModel.couleurSelectionneeHex,
                onSelectionnerCouleur = viewModel::selectionnerCouleur,
                epaisseursDisponibles = OptionsOutilsTableau.epaisseurs,
                epaisseurSelectionnee = viewModel.epaisseurSelectionnee,
                onSelectionnerEpaisseur = viewModel::selectionnerEpaisseur,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }

    if (viewModel.afficherDialogueCollaborateurs) {
        DialogueGestionCollaborateurs(
            viewModel = viewModel,
            onFermer = viewModel::fermerDialogueCollaborateurs
        )
    }

    if (viewModel.afficherConfirmationEffacement) {
        DialogueConfirmationEffacement(
            onConfirmer = viewModel::confirmerEffacementTableau,
            onAnnuler = viewModel::annulerEffacementTableau
        )
    }

    if (viewModel.afficherConfirmationQuitter) {
        DialogueConfirmationQuitter(
            sauvegardeEnCours = viewModel.sauvegardeEnCours,
            onSauvegarderEtQuitter = { viewModel.sauvegarderEtQuitter(onRetour) },
            onQuitterSansSauvegarder = { viewModel.confirmerQuitterSansSauvegarder(onRetour) },
            onAnnuler = viewModel::annulerQuitter
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopAppBarTableau(
    nomTableau: String,
    estAJour: Boolean,
    sauvegardeEnCours: Boolean,
    erreurSauvegarde: String?,
    onRetour: () -> Unit,
    onOuvrirCollaborateurs: () -> Unit,
    onSauvegarder: () -> Unit,
    onDemanderEffacement: () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                Text(text = nomTableau, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = when {
                                    erreurSauvegarde != null -> Color(0xFFDC2626)
                                    estAJour -> Color(0xFF16A34A)
                                    else -> Color(0xFFD97706)
                                },
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            erreurSauvegarde != null -> erreurSauvegarde
                            sauvegardeEnCours -> "Enregistrement..."
                            estAJour -> "À jour"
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
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour à l'accueil")
            }
        },
        actions = {
            IconButton(onClick = onOuvrirCollaborateurs) {
                Icon(imageVector = Icons.Default.PersonAdd, contentDescription = "Ajouter des collaborateurs")
            }
            FilledTonalButton(
                onClick = onSauvegarder,
                enabled = !estAJour && !sauvegardeEnCours,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.padding(end = 4.dp)
            ) {
                if (sauvegardeEnCours) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    if (estAJour) {
                        Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = if (estAJour) "À jour" else "Enregistrer",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            IconButton(onClick = onDemanderEffacement) {
                Icon(imageVector = Icons.Default.Delete, contentDescription = "Effacer le tableau")
            }
        }
    )
}