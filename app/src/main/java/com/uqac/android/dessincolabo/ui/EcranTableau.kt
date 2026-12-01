package com.uqac.android.dessincolabo.ui

import android.util.Log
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
import com.uqac.android.dessincolabo.GestionnaireRealtime
import com.uqac.android.dessincolabo.data.ElementTableauBdd
import com.uqac.android.dessincolabo.data.PaquetTraitDirect
import com.uqac.android.dessincolabo.data.ProprietesTraitBdd
import com.uqac.android.dessincolabo.network.SupabaseManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.*
import java.util.UUID
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranTableau(
    tableauId: String,
    nomTableau: String,
    onRetour: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val userId = remember {
        SupabaseManager.client.auth.currentUserOrNull()?.id ?: UUID.randomUUID().toString()
    }

    var tailleCanvas by remember { mutableStateOf(Size.Zero) }

    // États de sauvegarde globale partagée et dialogue collaborateurs
    var estAJour by remember { mutableStateOf(true) }
    var sauvegardeEnCours by remember { mutableStateOf(false) }
    var erreurSauvegarde by remember { mutableStateOf<String?>(null) }
    var afficherDialogueCollaborateurs by remember { mutableStateOf(false) }

    // Tous les traits sont stockés en ratios normalisés (0.0f..1.0f)
    val mesTraits = remember { mutableStateListOf<List<Offset>>() }
    val traitEnCours = remember { mutableStateListOf<Offset>() }
    val traitsAutres = remember { mutableStateMapOf<String, MutableList<Offset>>() }

    val pointsEnAttente = remember { mutableListOf<List<Float>>() }
    var traitActuelId by remember { mutableStateOf("") }

    // 1. Charger les éléments déjà enregistrés dans PostgreSQL à l'ouverture
    LaunchedEffect(tableauId) {
        try {
            val elements = SupabaseManager.client.from("elements_tableau")
                .select {
                    filter { eq("tableau_id", tableauId) }
                    order("z_index", Order.ASCENDING)
                }
                .decodeList<ElementTableauBdd>()

            mesTraits.clear()
            traitsAutres.clear()
            elements.filter { it.typeElement == "trait" }.forEach { el ->
                val ratios = el.proprietes.points.mapNotNull { coord ->
                    if (coord.size == 2) Offset(coord[0], coord[1]) else null
                }
                if (ratios.isNotEmpty()) {
                    mesTraits.add(ratios)
                }
            }
            estAJour = true
        } catch (e: Exception) {
            Log.e("RealtimeTableau", "Erreur chargement BDD pour le tableau $tableauId", e)
        }
    }

    // 2. Gestionnaire Realtime (traits en direct + statut de sauvegarde globale)
    val gestionnaire = remember(tableauId) {
        GestionnaireRealtime(
            tableauId = tableauId,
            nomTableau = nomTableau,
            monUtilisateurId = userId,
            scope = scope,
            onPaquetRecu = { paquet ->
                val listePoints = traitsAutres.getOrPut(paquet.traitId) { mutableStateListOf() }
                paquet.points.forEach { coord ->
                    if (coord.size == 2) {
                        listePoints.add(Offset(coord[0], coord[1]))
                    }
                }
                // Dès qu'un collaborateur ajoute un trait, le tableau n'est plus à jour
                estAJour = false
            },
            onStatutSauvegardeRecu = { nouveauStatut ->
                estAJour = nouveauStatut
                erreurSauvegarde = null
            }
        )
    }

    // 3. Fonction d'enregistrement global en base de données
    fun sauvegarderTableauGlobal() {
        if (sauvegardeEnCours || estAJour) return
        sauvegardeEnCours = true
        erreurSauvegarde = null

        scope.launch {
            try {
                val tousLesTraits = buildList {
                    addAll(mesTraits)
                    addAll(traitsAutres.values.map { it.toList() })
                }.filter { it.isNotEmpty() }

                val lignesBdd = tousLesTraits.mapIndexed { index, ratios ->
                    ElementTableauBdd(
                        tableauId = tableauId,
                        auteurId = SupabaseManager.client.auth.currentUserOrNull()?.id,
                        typeElement = "trait",
                        couleurHex = "#000000",
                        epaisseur = 8.0f,
                        zIndex = index,
                        proprietes = ProprietesTraitBdd(
                            points = ratios.map { listOf(it.x, it.y) }
                        )
                    )
                }

                // Remplacer l'ancien état par la version complète actuelle
                SupabaseManager.client.from("elements_tableau").delete {
                    filter { eq("tableau_id", tableauId) }
                }
                if (lignesBdd.isNotEmpty()) {
                    SupabaseManager.client.from("elements_tableau").insert(lignesBdd)
                }

                // Passer le statut à "À jour" localement ET chez tous les collaborateurs
                estAJour = true
                gestionnaire.diffuserStatutSauvegarde(estAJour = true)
                Log.i("RealtimeTableau", "Tableau '$nomTableau' enregistré (${lignesBdd.size} traits)")
            } catch (e: Exception) {
                erreurSauvegarde = "Échec sauvegarde"
                Log.e("RealtimeTableau", "Erreur lors de la sauvegarde BDD", e)
            } finally {
                sauvegardeEnCours = false
            }
        }
    }

    // 4. Connexion au canal WebSocket et envoi groupé toutes les 60 ms
    DisposableEffect(tableauId) {
        val jobConnexion = scope.launch {
            try {
                gestionnaire.connecter()
            } catch (e: Exception) {
                Log.e("RealtimeTableau", "Échec connexion au tableau $nomTableau", e)
            }
        }

        val jobEnvoi = scope.launch {
            while (isActive) {
                delay(60L)
                if (pointsEnAttente.isNotEmpty() && traitActuelId.isNotEmpty()) {
                    val lot = pointsEnAttente.toList()
                    pointsEnAttente.clear()
                    gestionnaire.envoyerPaquet(
                        PaquetTraitDirect(
                            traitId = traitActuelId,
                            auteurId = userId,
                            couleurHex = "#000000",
                            epaisseur = 8f,
                            points = lot
                        )
                    )
                }
            }
        }

        onDispose {
            jobConnexion.cancel()
            jobEnvoi.cancel()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    gestionnaire.deconnecter()
                } catch (_: Exception) { }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = nomTableau,
                            maxLines = 1,
                            style = MaterialTheme.typography.titleMedium
                        )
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
                                    erreurSauvegarde != null -> erreurSauvegarde!!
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
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour à l'accueil"
                        )
                    }
                },
                actions = {
                    // Bouton pour inviter/retirer des collaborateurs
                    IconButton(onClick = { afficherDialogueCollaborateurs = true }) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Ajouter des collaborateurs"
                        )
                    }

                    // Bouton Enregistrer global
                    FilledTonalButton(
                        onClick = { sauvegarderTableauGlobal() },
                        enabled = !estAJour && !sauvegardeEnCours,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        if (sauvegardeEnCours) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            if (estAJour) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = if (estAJour) "À jour" else "Enregistrer",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Bouton Effacer le tableau
                    IconButton(onClick = {
                        if (mesTraits.isNotEmpty() || traitsAutres.isNotEmpty()) {
                            mesTraits.clear()
                            traitEnCours.clear()
                            traitsAutres.clear()
                            estAJour = false
                        }
                    }) {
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
            val nombreTraitsLocaux = mesTraits.size
            val nombrePointsEnCours = traitEnCours.size
            val versionTraitsAutres = traitsAutres.values.sumOf { it.size }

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
                                traitActuelId = UUID.randomUUID().toString()
                                traitEnCours.clear()
                                traitEnCours.add(ratio)
                                pointsEnAttente.add(listOf(ratio.x, ratio.y))
                                estAJour = false
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                if (tailleCanvas.width <= 0f || tailleCanvas.height <= 0f) return@detectDragGestures

                                val pos = change.position
                                val ratio = Offset(
                                    x = (pos.x / tailleCanvas.width).coerceIn(0f, 1f),
                                    y = (pos.y / tailleCanvas.height).coerceIn(0f, 1f)
                                )
                                val dernier = traitEnCours.lastOrNull()
                                if (dernier == null || hypot(ratio.x - dernier.x, ratio.y - dernier.y) >= 0.003f) {
                                    traitEnCours.add(ratio)
                                    pointsEnAttente.add(listOf(ratio.x, ratio.y))
                                }
                            },
                            onDragEnd = {
                                if (traitEnCours.isNotEmpty()) {
                                    mesTraits.add(traitEnCours.toList())
                                    traitEnCours.clear()
                                }

                                val restants = pointsEnAttente.toList()
                                pointsEnAttente.clear()
                                val idFinal = traitActuelId
                                traitActuelId = ""

                                if (restants.isNotEmpty() && idFinal.isNotEmpty()) {
                                    scope.launch {
                                        gestionnaire.envoyerPaquet(
                                            PaquetTraitDirect(
                                                traitId = idFinal,
                                                auteurId = userId,
                                                couleurHex = "#000000",
                                                epaisseur = 8f,
                                                points = restants,
                                                estTermine = true
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                if (traitEnCours.isNotEmpty()) {
                                    mesTraits.add(traitEnCours.toList())
                                    traitEnCours.clear()
                                }
                                pointsEnAttente.clear()
                                traitActuelId = ""
                            }
                        )
                    }
            ) {
                @Suppress("UNUSED_EXPRESSION")
                nombreTraitsLocaux + nombrePointsEnCours + versionTraitsAutres

                traitsAutres.values.forEach { ratios ->
                    dessinerTraitLisseNormalise(ratios, Color.Black, 8f)
                }
                mesTraits.forEach { ratios ->
                    dessinerTraitLisseNormalise(ratios, Color.Black, 8f)
                }
                dessinerTraitLisseNormalise(traitEnCours, Color.Black, 8f)
            }
        }
    }

    if (afficherDialogueCollaborateurs) {
        DialogueGestionCollaborateurs(
            tableauId = tableauId,
            monUtilisateurId = userId,
            onFermer = { afficherDialogueCollaborateurs = false }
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