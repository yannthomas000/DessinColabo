package com.uqac.android.dessincolabo.ui.tableau

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.uqac.android.dessincolabo.data.ElementCollaborateurEnCours
import com.uqac.android.dessincolabo.data.ElementDessine
import com.uqac.android.dessincolabo.data.EtatCameraTableau
import com.uqac.android.dessincolabo.data.HAUTEUR_TABLEAU_FACTEUR
import com.uqac.android.dessincolabo.data.LARGEUR_TABLEAU_FACTEUR
import com.uqac.android.dessincolabo.data.OutilDessin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.abs

@Composable
fun TableauCanvas(
    cleGestes: Any,
    camera: EtatCameraTableau,
    onChangerCamera: (EtatCameraTableau) -> Unit,
    onDebutGeste: (Offset) -> Unit,
    onMouvementGeste: (Offset) -> Unit,
    onFinGeste: () -> Unit,
    onAnnulerGeste: () -> Unit,
    elementsAutres: Map<String, ElementCollaborateurEnCours>,
    mesElements: List<ElementDessine>,
    pointsEnCours: List<Offset>,
    outilActif: OutilDessin,
    couleurActuelleHex: String,
    epaisseurActuelle: Float,
    indexElementActif: Int?
) {
    val cacheImages = remember { mutableStateMapOf<String, ImageBitmap>() }

    val urlsAcharger = remember(mesElements.size, elementsAutres.size) {
        (mesElements.mapNotNull { it.urlImage } +
                elementsAutres.values.mapNotNull { it.urlImage }).distinct()
    }
    val cameraAJour by rememberUpdatedState(camera)
    val onDebutGesteAJour by rememberUpdatedState(onDebutGeste)
    val onMouvementGesteAJour by rememberUpdatedState(onMouvementGeste)
    val onFinGesteAJour by rememberUpdatedState(onFinGeste)
    val onAnnulerGesteAJour by rememberUpdatedState(onAnnulerGeste)
    val onChangerCameraAJour by rememberUpdatedState(onChangerCamera)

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

    val versionElements = mesElements.size +
            pointsEnCours.size +
            elementsAutres.size +
            elementsAutres.values.sumOf { it.points.size } +
            cacheImages.size +
            (indexElementActif ?: -1)

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFE2E8F0))
    ) {
        val largeurEcranPx = with(density) { maxWidth.toPx() }
        val hauteurEcranPx = with(density) { maxHeight.toPx() }

        val largeurTotalePx = largeurEcranPx * LARGEUR_TABLEAU_FACTEUR
        val hauteurTotalePx = hauteurEcranPx * HAUTEUR_TABLEAU_FACTEUR
        val largeurTotaleDp = with(density) { largeurTotalePx.toDp() }
        val hauteurTotaleDp = with(density) { hauteurTotalePx.toDp() }

        Box(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(cleGestes, largeurTotalePx, hauteurTotalePx) {
                    awaitEachGesture {
                        val premierContact = awaitFirstDown(requireUnconsumed = false)
                        if (largeurTotalePx <= 0f || hauteurTotalePx <= 0f) return@awaitEachGesture

                        var modeDeuxDoigts = false
                        var zoomCourant = cameraAJour.zoom
                        var decalageCourant = cameraAJour.decalage

                        fun bornerDecalage(dec: Offset, zoom: Float): Offset {
                            val minX = largeurEcranPx - (largeurTotalePx * zoom) - 120f
                            val maxX = 120f
                            val minY = hauteurEcranPx - (hauteurTotalePx * zoom) - 120f
                            val maxY = 120f
                            return Offset(
                                x = dec.x.coerceIn(minOf(minX, maxX), maxOf(minX, maxX)),
                                y = dec.y.coerceIn(minOf(minY, maxY), maxOf(minY, maxY))
                            )
                        }

                        fun versRatioGrandTableau(posEcran: Offset): Offset {
                            val xFeuille = (posEcran.x - decalageCourant.x) / zoomCourant
                            val yFeuille = (posEcran.y - decalageCourant.y) / zoomCourant
                            return Offset(
                                x = (xFeuille / largeurTotalePx).coerceIn(0f, 1f),
                                y = (yFeuille / hauteurTotalePx).coerceIn(0f, 1f)
                            )
                        }

                        onDebutGesteAJour(versRatioGrandTableau(premierContact.position))

                        do {
                            val event = awaitPointerEvent()
                            val touchesActives = event.changes.filter { it.pressed }

                            if (touchesActives.size >= 2) {
                                if (!modeDeuxDoigts) {
                                    modeDeuxDoigts = true
                                    onAnnulerGesteAJour()
                                }
                                zoomCourant = (zoomCourant * event.calculateZoom()).coerceIn(0.35f, 4.0f)
                                decalageCourant = bornerDecalage(
                                    decalageCourant + event.calculatePan(),
                                    zoomCourant
                                )
                                onChangerCameraAJour(
                                    EtatCameraTableau(
                                        zoom = zoomCourant,
                                        decalage = decalageCourant
                                    )
                                )
                                event.changes.forEach { it.consume() }
                            } else if (touchesActives.size == 1 && !modeDeuxDoigts) {
                                val changement = touchesActives.first()
                                changement.consume()
                                onMouvementGesteAJour(versRatioGrandTableau(changement.position))
                            }
                        } while (event.changes.any { it.pressed })

                        if (!modeDeuxDoigts) {
                            onFinGesteAJour()
                        }
                    }
                }
        ) {
            Canvas(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .size(width = largeurTotaleDp, height = hauteurTotaleDp)
                    .graphicsLayer {
                        scaleX = camera.zoom
                        scaleY = camera.zoom
                        translationX = camera.decalage.x
                        translationY = camera.decalage.y
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                    .background(Color.White)
            ) {
                @Suppress("UNUSED_EXPRESSION")
                versionElements

                val largeurTotale = size.width
                val hauteurTotale = size.height

                dessinerGrilleTableau(largeurTotale, hauteurTotale)

                elementsAutres.values.forEach { elCollab ->
                    dessinerElementNormalise(
                        typeElement = elCollab.typeElement,
                        ratios = elCollab.points,
                        couleur = convertirHexEnCouleur(elCollab.couleurHex),
                        epaisseur = elCollab.epaisseur,
                        largeurTableau = largeurTotale,
                        hauteurTableau = hauteurTotale,
                        imageBitmap = elCollab.urlImage?.let { cacheImages[it] }
                    )
                }

                mesElements.forEachIndexed { index, el ->
                    dessinerElementNormalise(
                        typeElement = el.typeElement,
                        ratios = el.points,
                        couleur = convertirHexEnCouleur(el.couleurHex),
                        epaisseur = el.epaisseur,
                        largeurTableau = largeurTotale,
                        hauteurTableau = hauteurTotale,
                        imageBitmap = el.urlImage?.let { cacheImages[it] },
                        afficherPoigneesImage = (outilActif == OutilDessin.DEPLACER && el.typeElement == "image") ||
                                index == indexElementActif
                    )
                }

                dessinerElementNormalise(
                    typeElement = outilActif.typeBdd,
                    ratios = pointsEnCours,
                    couleur = convertirHexEnCouleur(couleurActuelleHex),
                    epaisseur = epaisseurActuelle,
                    largeurTableau = largeurTotale,
                    hauteurTableau = hauteurTotale
                )
            }
        }
    }
}

fun convertirHexEnCouleur(hex: String): Color {
    return try {
        Color(hex.toColorInt())
    } catch (_: Exception) {
        Color.Black
    }
}

private fun DrawScope.dessinerGrilleTableau(largeur: Float, hauteur: Float) {
    val pas = 48.dp.toPx()
    val couleurGrille = Color(0xFFF1F5F9)
    var x = 0f
    while (x <= largeur) {
        drawLine(couleurGrille, Offset(x, 0f), Offset(x, hauteur), strokeWidth = 1f)
        x += pas
    }
    var y = 0f
    while (y <= hauteur) {
        drawLine(couleurGrille, Offset(0f, y), Offset(largeur, y), strokeWidth = 1f)
        y += pas
    }
    drawRect(
        color = Color(0xFF94A3B8),
        topLeft = Offset.Zero,
        size = Size(largeur, hauteur),
        style = Stroke(width = 3.dp.toPx())
    )
}

private fun DrawScope.dessinerElementNormalise(
    typeElement: String,
    ratios: List<Offset>,
    couleur: Color,
    epaisseur: Float,
    largeurTableau: Float,
    hauteurTableau: Float,
    imageBitmap: ImageBitmap? = null,
    afficherPoigneesImage: Boolean = false
) {
    if (ratios.isEmpty() || largeurTableau <= 0f || hauteurTableau <= 0f) return

    when (typeElement) {
        "image" -> {
            if (ratios.size < 2) return
            val p1 = Offset(ratios[0].x * largeurTableau, ratios[0].y * hauteurTableau)
            val p2 = Offset(ratios[1].x * largeurTableau, ratios[1].y * hauteurTableau)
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
                drawRect(
                    color = Color(0xFFE2E8F0),
                    topLeft = Offset(gauche, haut),
                    size = Size(largeur, hauteur)
                )
            }

            if (afficherPoigneesImage) {
                drawRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(gauche, haut),
                    size = Size(largeur, hauteur),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
                val rayonPoignee = 10.dp.toPx()
                val coinBasDroit = Offset(gauche + largeur, haut + hauteur)
                drawCircle(color = Color.White, radius = rayonPoignee, center = coinBasDroit)
                drawCircle(
                    color = Color(0xFF2563EB),
                    radius = rayonPoignee,
                    center = coinBasDroit,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }
        "rectangle", "cercle" -> {
            if (ratios.size < 2) return
            val p1 = Offset(ratios[0].x * largeurTableau, ratios[0].y * hauteurTableau)
            val p2 = Offset(ratios[1].x * largeurTableau, ratios[1].y * hauteurTableau)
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
        else -> dessinerTraitLisseNormalise(ratios, couleur, epaisseur, largeurTableau, hauteurTableau)
    }
}

private fun DrawScope.dessinerTraitLisseNormalise(
    ratios: List<Offset>,
    couleur: Color,
    epaisseur: Float,
    largeurTableau: Float,
    hauteurTableau: Float
) {
    if (ratios.isEmpty() || largeurTableau <= 0f || hauteurTableau <= 0f) return
    val points = ratios.map { Offset(it.x * largeurTableau, it.y * hauteurTableau) }

    if (points.size == 1) {
        drawCircle(color = couleur, radius = epaisseur / 2f, center = points[0])
        return
    }

    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            quadraticTo(prev.x, prev.y, (prev.x + curr.x) / 2f, (prev.y + curr.y) / 2f)
        }
        lineTo(points.last().x, points.last().y)
    }

    drawPath(
        path = path,
        color = couleur,
        style = Stroke(width = epaisseur, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}