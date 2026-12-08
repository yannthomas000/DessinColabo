package com.uqac.android.dessincolabo.ui.ecrans

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.uqac.android.dessincolabo.ui.DialogueGestionCollaborateurs
import com.uqac.android.dessincolabo.ui.viewmodel.OutilDessin
import com.uqac.android.dessincolabo.ui.viewmodel.TableauViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranTableau(
    viewModel: TableauViewModel,
    onRetour: () -> Unit
) {
    var panneauOutilsOuvert by remember { mutableStateOf(false) }

    // États de caméra (navigation à 2 doigts : zoom et déplacement de la vue)
    var zoomVue by remember { mutableFloatStateOf(1f) }
    var decalageVue by remember { mutableStateOf(Offset.Zero) }

    BackHandler(enabled = !viewModel.estAJour) {
        viewModel.tenterRetour(onRetour)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cacheImages = remember { mutableStateMapOf<String, ImageBitmap>() }

    // Sélecteur de photo natif Android
    val lanceurGalerie = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            // Affiche immédiatement le chargement dès le retour de la galerie
            viewModel.demarrerChargementImage()
            scope.launch(Dispatchers.IO) {
                try {
                    val octets = context.contentResolver.openInputStream(uri)?.use { flux ->
                        val bitmapOriginal = BitmapFactory.decodeStream(flux) ?: return@use null
                        val sortie = ByteArrayOutputStream()
                        bitmapOriginal.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, sortie)
                        sortie.toByteArray()
                    }
                    withContext(Dispatchers.Main) {
                        if (octets != null) {
                            viewModel.importerImageSurTableau(octets)
                        } else {
                            viewModel.annulerChargementImage()
                        }
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) {
                        viewModel.annulerChargementImage()
                    }
                }
            }
        }
    }

    // Téléchargement automatique des images présentes sur le tableau
    val urlsAcharger = remember(viewModel.mesElements.size, viewModel.elementsAutres.size) {
        (viewModel.mesElements.mapNotNull { it.urlImage } +
                viewModel.elementsAutres.values.mapNotNull { it.urlImage }).distinct()
    }

    LaunchedEffect(urlsAcharger) {
        urlsAcharger.forEach { url ->
            if (!cacheImages.containsKey(url)) {
                launch(Dispatchers.IO) {
                    try {
                        val bytes = URL(url).openStream().use { it.readBytes() }
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            withContext(Dispatchers.Main) {
                                cacheImages[url] = bmp.asImageBitmap()
                            }
                        }
                    } catch (_: Exception) { }
                }
            }
        }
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
                .background(Color(0xFFF1F5F9)) // Fond extérieur léger quand on déplace la feuille
                .clipToBounds()
                .pointerInput(viewModel.tableauId) {
                    // Gestionnaire multi-touch : 1 doigt = outil actif, 2+ doigts = bouger/zoomer l'écran
                    awaitEachGesture {
                        val premierContact = awaitFirstDown(requireUnconsumed = false)
                        panneauOutilsOuvert = false

                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        if (w <= 0f || h <= 0f) return@awaitEachGesture

                        // Convertit la position écran (px) en coordonnées normalisées (0..1) sur la feuille zoomée/déplacée
                        fun versRatioTableau(posEcran: Offset): Offset {
                            val xFeuille = (posEcran.x - decalageVue.x) / zoomVue
                            val yFeuille = (posEcran.y - decalageVue.y) / zoomVue
                            return Offset(
                                x = (xFeuille / w).coerceIn(0f, 1f),
                                y = (yFeuille / h).coerceIn(0f, 1f)
                            )
                        }

                        var enModeNavigationDeuxDoigts = false
                        viewModel.demarrerForme(versRatioTableau(premierContact.position))

                        do {
                            val event = awaitPointerEvent()
                            val touchesActives = event.changes.filter { it.pressed }

                            if (touchesActives.size >= 2) {
                                // Passage en mode navigation 2 doigts : on annule l'éventuel début de trait
                                if (!enModeNavigationDeuxDoigts) {
                                    enModeNavigationDeuxDoigts = true
                                    viewModel.annulerFormeEnCours()
                                }
                                val pan = event.calculatePan()
                                val zoomChange = event.calculateZoom()

                                zoomVue = (zoomVue * zoomChange).coerceIn(0.6f, 4.0f)
                                decalageVue += pan

                                event.changes.forEach { it.consume() }
                            } else if (touchesActives.size == 1 && !enModeNavigationDeuxDoigts) {
                                val changement = touchesActives.first()
                                changement.consume()
                                viewModel.mettreAJourForme(versRatioTableau(changement.position))
                            }
                        } while (event.changes.any { it.pressed })

                        if (!enModeNavigationDeuxDoigts) {
                            viewModel.terminerForme()
                        }
                    }
                }
        ) {
            val nombreElementsLocaux = viewModel.mesElements.size
            val nombrePointsEnCours = viewModel.pointsEnCours.size
            val versionElementsAutres = viewModel.elementsAutres.values.sumOf { it.points.size }

            // Feuille de dessin transformable (Zoom + Déplacement à 2 doigts)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomVue
                        scaleY = zoomVue
                        translationX = decalageVue.x
                        translationY = decalageVue.y
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                    .background(Color.White)
            ) {
                @Suppress("UNUSED_EXPRESSION")
                nombreElementsLocaux + nombrePointsEnCours + versionElementsAutres + cacheImages.size + (viewModel.indexElementDeplace ?: -1)

                // 1. Éléments des autres collaborateurs
                viewModel.elementsAutres.values.forEach { elCollab ->
                    dessinerElementNormalise(
                        typeElement = elCollab.typeElement,
                        ratios = elCollab.points,
                        couleur = convertirHexEnCouleur(elCollab.couleurHex),
                        epaisseur = elCollab.epaisseur,
                        imageBitmap = elCollab.urlImage?.let { cacheImages[it] }
                    )
                }

                // 2. Mes éléments terminés
                viewModel.mesElements.forEachIndexed { index, el ->
                    dessinerElementNormalise(
                        typeElement = el.typeElement,
                        ratios = el.points,
                        couleur = convertirHexEnCouleur(el.couleurHex),
                        epaisseur = el.epaisseur,
                        imageBitmap = el.urlImage?.let { cacheImages[it] },
                        estSelectionnePourDeplacement = (viewModel.outilSelectionne == OutilDessin.DEPLACER &&
                                (el.typeElement == "image" || index == viewModel.indexElementDeplace))
                    )
                }

                // 3. Ma forme en cours de tracé
                dessinerElementNormalise(
                    typeElement = viewModel.outilSelectionne.typeBdd,
                    ratios = viewModel.pointsEnCours,
                    couleur = convertirHexEnCouleur(viewModel.couleurSelectionneeHex),
                    epaisseur = viewModel.epaisseurSelectionnee
                )
            }

            // Indicateur de zoom / recentrage en haut à gauche si on a bougé la vue à 2 doigts
            if (zoomVue != 1f || decalageVue != Offset.Zero) {
                Surface(
                    onClick = {
                        zoomVue = 1f
                        decalageVue = Offset.Zero
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "${(zoomVue * 100).toInt()}% • Recentrer",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Bandeau d'aide quand l'outil "Bouger" est actif
            if (viewModel.outilSelectionne == OutilDessin.DEPLACER) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = "Glissez une image avec 1 doigt pour la déplacer",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Indicateur visuel de chargement pendant l'envoi de l'image
            if (viewModel.importImageEnCours) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.align(Alignment.Center)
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

            // Panneau d'outils flottant en bas à droite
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
                        .padding(14.dp)
                        .width(300.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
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
                                Box(
                                    modifier = Modifier.size(24.dp),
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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

        // Bouton rond principal en bas à droite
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
    epaisseur: Float,
    imageBitmap: ImageBitmap? = null,
    estSelectionnePourDeplacement: Boolean = false
) {
    if (ratios.isEmpty() || size.width <= 0f || size.height <= 0f) return

    when (typeElement) {
        "image" -> {
            if (ratios.size < 2) return
            val p1 = Offset(ratios[0].x * size.width, ratios[0].y * size.height)
            val p2 = Offset(ratios[1].x * size.width, ratios[1].y * size.height)

            val gauche = minOf(p1.x, p2.x)
            val haut = minOf(p1.y, p2.y)
            val largeur = abs(p2.x - p1.x).coerceAtLeast(1f)
            val hauteur = abs(p2.y - p1.y).coerceAtLeast(1f)

            if (imageBitmap != null) {
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(gauche.toInt(), haut.toInt()),
                    dstSize = IntSize(largeur.toInt(), hauteur.toInt())
                )
            } else {
                // Placeholder visuel tant que l'image se télécharge depuis Supabase Storage
                drawRect(
                    color = Color(0xFFE2E8F0),
                    topLeft = Offset(gauche, haut),
                    size = Size(largeur, hauteur)
                )
            }

            // Cadre pointillé bleu autour de l'image quand l'outil "Bouger" est actif
            if (estSelectionnePourDeplacement) {
                drawRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(gauche, haut),
                    size = Size(largeur, hauteur),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
        }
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