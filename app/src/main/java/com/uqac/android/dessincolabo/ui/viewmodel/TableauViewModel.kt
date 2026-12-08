package com.uqac.android.dessincolabo.ui.viewmodel

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.uqac.android.dessincolabo.data.ElementTableauBdd
import com.uqac.android.dessincolabo.data.PaquetEtatInitialComplet
import com.uqac.android.dessincolabo.data.PaquetTraitDirect
import com.uqac.android.dessincolabo.data.ProfilUtilisateurBdd
import com.uqac.android.dessincolabo.data.ProprietesTraitBdd
import com.uqac.android.dessincolabo.network.GestionnaireRealtime
import com.uqac.android.dessincolabo.repository.AuthRepository
import com.uqac.android.dessincolabo.repository.TableauRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot

enum class OutilDessin(
    val libelle: String,
    val typeBdd: String,
    val aBesoinCouleur: Boolean,
    val aBesoinEpaisseur: Boolean
) {
    CRAYON("Crayon", "trait", aBesoinCouleur = true, aBesoinEpaisseur = true),
    RECTANGLE("Rectangle", "rectangle", aBesoinCouleur = true, aBesoinEpaisseur = true),
    CERCLE("Rond", "cercle", aBesoinCouleur = true, aBesoinEpaisseur = true),
    DEPLACER("Bouger", "deplacer", aBesoinCouleur = false, aBesoinEpaisseur = false),
    IMAGE("Image", "image", aBesoinCouleur = false, aBesoinEpaisseur = false)
}

data class ElementDessine(
    val id: String = UUID.randomUUID().toString(),
    val typeElement: String, // "trait", "rectangle", "cercle", "image"
    val points: List<Offset>,
    val couleurHex: String,
    val epaisseur: Float,
    val urlImage: String? = null
)

data class ElementCollaborateurEnCours(
    val typeElement: String,
    val points: SnapshotStateList<Offset> = mutableStateListOf(),
    val couleurHex: String,
    val epaisseur: Float,
    val urlImage: String? = null
)

@Serializable
data class ElementInitialDto(
    val typeElement: String = "trait",
    val couleurHex: String = "#000000",
    val epaisseur: Float = 8f,
    val points: List<List<Float>>,
    val urlImage: String? = null
)

class TableauViewModel(
    val tableauId: String,
    val nomTableau: String,
    private val tableauRepository: TableauRepository = TableauRepository(),
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    val monUtilisateurId: String = authRepository.getUtilisateurActuelId() ?: UUID.randomUUID().toString()

    // --- Choix pour le panneau d'outils ---
    val couleursDisponibles = listOf(
        "#000000", // Noir
        "#DC2626", // Rouge
        "#2563EB", // Bleu
        "#16A34A", // Vert
        "#D97706", // Orange
        "#7C3AED"  // Violet
    )
    val epaisseursDisponibles = listOf(4f, 8f, 16f, 26f)

    var outilSelectionne by mutableStateOf(OutilDessin.CRAYON)
        private set
    var couleurSelectionneeHex by mutableStateOf(couleursDisponibles.first())
        private set
    var epaisseurSelectionnee by mutableStateOf(8f)
        private set

    fun selectionnerOutil(outil: OutilDessin) {
        outilSelectionne = outil
    }

    fun selectionnerCouleur(hex: String) {
        couleurSelectionneeHex = hex
    }

    fun selectionnerEpaisseur(epaisseur: Float) {
        epaisseurSelectionnee = epaisseur
    }

    // États du tableau et sauvegarde
    var estAJour by mutableStateOf(true)
        private set
    var sauvegardeEnCours by mutableStateOf(false)
        private set
    var erreurSauvegarde by mutableStateOf<String?>(null)
        private set

    // Éléments locaux, en cours et collaborateurs (coordonnées normalisées 0f..1f)
    val mesElements = mutableStateListOf<ElementDessine>()
    val pointsEnCours = mutableStateListOf<Offset>()
    val elementsAutres = mutableStateMapOf<String, ElementCollaborateurEnCours>()

    private val pointsEnAttente = mutableListOf<List<Float>>()
    private var elementActuelId = ""

    // État de déplacement d'un élément (image ou forme)
    var indexElementDeplace by mutableStateOf<Int?>(null)
        private set
    private var dernierPointDeplacement: Offset? = null
    private var envoiDeplacementEnAttente: ElementDessine? = null

    // États du dialogue collaborateurs
    var afficherDialogueCollaborateurs by mutableStateOf(false)
        private set
    var tousLesProfils by mutableStateOf<List<ProfilUtilisateurBdd>>(emptyList())
        private set
    val membresActuels = mutableStateMapOf<String, String>()
    var chargementCollaborateurs by mutableStateOf(false)
        private set
    var actionCollaborateurEnCoursId by mutableStateOf<String?>(null)
        private set
    var messageErreurCollaborateurs by mutableStateOf<String?>(null)
        private set

    var importImageEnCours by mutableStateOf(false)
        private set

    // États des dialogues de confirmation
    var afficherConfirmationEffacement by mutableStateOf(false)
        private set
    var afficherConfirmationQuitter by mutableStateOf(false)
        private set

    private var etatInitialSynchronise = false
    private var jobEnvoi: Job? = null

    private val gestionnaireRealtime: GestionnaireRealtime = GestionnaireRealtime(
        tableauId = tableauId,
        nomTableau = nomTableau,
        monUtilisateurId = monUtilisateurId,
        scope = viewModelScope,
        onPaquetRecu = { paquet ->
            // Si l'élément était déjà dans mesElements (ex: image déplacée par un collaborateur), on le met à jour sur place
            val indexLocal = mesElements.indexOfFirst { it.id == paquet.traitId }
            if (indexLocal != -1) {
                val nouveauxPoints = paquet.points.mapNotNull { coord ->
                    if (coord.size == 2) Offset(coord[0], coord[1]) else null
                }
                if (nouveauxPoints.isNotEmpty()) {
                    mesElements[indexLocal] = mesElements[indexLocal].copy(points = nouveauxPoints)
                }
                estAJour = false
                return@GestionnaireRealtime
            }

            val elementCollab = elementsAutres.getOrPut(paquet.traitId) {
                ElementCollaborateurEnCours(
                    typeElement = paquet.typeElement,
                    couleurHex = paquet.couleurHex,
                    epaisseur = paquet.epaisseur,
                    urlImage = paquet.urlImage
                )
            }

            if (paquet.urlImage != null && elementCollab.urlImage == null) {
                elementsAutres[paquet.traitId] = ElementCollaborateurEnCours(
                    typeElement = paquet.typeElement,
                    points = elementCollab.points,
                    couleurHex = paquet.couleurHex,
                    epaisseur = paquet.epaisseur,
                    urlImage = paquet.urlImage
                )
            }

            if (paquet.typeElement == "rectangle" || paquet.typeElement == "cercle" || paquet.typeElement == "image") {
                elementCollab.points.clear()
                paquet.points.forEach { coord ->
                    if (coord.size == 2) {
                        elementCollab.points.add(Offset(coord[0], coord[1]))
                    }
                }
            } else {
                paquet.points.forEach { coord ->
                    if (coord.size == 2) {
                        elementCollab.points.add(Offset(coord[0], coord[1]))
                    }
                }
            }
            estAJour = false
        },
        onStatutSauvegardeRecu = { nouveauStatut ->
            estAJour = nouveauStatut
            erreurSauvegarde = null
        },
        onEffacementRecu = {
            viderElementsLocaux()
            estAJour = false
        },
        onDemandeEtatInitialRecue = {
            if (!estAJour) {
                val tousLesElementsActuels = rassemblerTousLesElements()
                    .map { el -> el.points.map { listOf(it.x, it.y) } }

                viewModelScope.launch {
                    gestionnaireRealtime.envoyerEtatInitialComplet(
                        PaquetEtatInitialComplet(
                            expediteurId = monUtilisateurId,
                            estAJour = false,
                            traits = tousLesElementsActuels
                        )
                    )
                }
            }
        },
        onEtatInitialCompletRecu = { etat ->
            if (!etatInitialSynchronise && estAJour) {
                etatInitialSynchronise = true
                viderElementsLocaux()
                etat.traits.forEach { listeCoords ->
                    val ratios = listeCoords.mapNotNull { coord ->
                        if (coord.size == 2) Offset(coord[0], coord[1]) else null
                    }
                    if (ratios.isNotEmpty()) {
                        mesElements.add(
                            ElementDessine(
                                typeElement = "trait",
                                points = ratios,
                                couleurHex = "#000000",
                                epaisseur = 8f
                            )
                        )
                    }
                }
                estAJour = etat.estAJour
            }
        }
    )

    init {
        chargerElementsInitiaux()
        demarrerRealtime()
    }

    private fun chargerElementsInitiaux() {
        viewModelScope.launch {
            try {
                val elements = tableauRepository.recupererElementsTableau(tableauId)
                if (!etatInitialSynchronise && estAJour) {
                    mesElements.clear()
                    elementsAutres.clear()
                    elements.forEach { el ->
                        val ratios = el.proprietes.points.mapNotNull { coord ->
                            if (coord.size == 2) Offset(coord[0], coord[1]) else null
                        }
                        if (ratios.isNotEmpty()) {
                            mesElements.add(
                                ElementDessine(
                                    id = el.id ?: UUID.randomUUID().toString(),
                                    typeElement = el.typeElement,
                                    points = ratios,
                                    couleurHex = el.couleurHex,
                                    epaisseur = el.epaisseur,
                                    urlImage = el.proprietes.urlImage
                                )
                            )
                        }
                    }
                    estAJour = true
                }
            } catch (e: Exception) {
                Log.e("TableauViewModel", "Erreur chargement BDD pour le tableau $tableauId", e)
            }
        }
    }

    fun demarrerChargementImage() {
        importImageEnCours = true
        erreurSauvegarde = null
    }

    fun annulerChargementImage() {
        importImageEnCours = false
    }

    fun importerImageSurTableau(octetsImage: ByteArray) {
        importImageEnCours = true
        erreurSauvegarde = null

        viewModelScope.launch {
            try {
                val urlPublique = tableauRepository.televerserImage(tableauId, octetsImage)
                val idImage = UUID.randomUUID().toString()
                val coinsDefaut = listOf(Offset(0.25f, 0.25f), Offset(0.75f, 0.65f))

                mesElements.add(
                    ElementDessine(
                        id = idImage,
                        typeElement = "image",
                        points = coinsDefaut,
                        couleurHex = "#000000",
                        epaisseur = 1f,
                        urlImage = urlPublique
                    )
                )
                estAJour = false
                // Passe automatiquement sur l'outil Bouger pour pouvoir placer l'image tout de suite
                outilSelectionne = OutilDessin.DEPLACER

                gestionnaireRealtime.envoyerPaquet(
                    PaquetTraitDirect(
                        traitId = idImage,
                        auteurId = monUtilisateurId,
                        typeElement = "image",
                        points = coinsDefaut.map { listOf(it.x, it.y) },
                        urlImage = urlPublique,
                        estTermine = true
                    )
                )
            } catch (e: Exception) {
                erreurSauvegarde = "Échec import image"
                Log.e("TableauViewModel", "Erreur upload image Supabase", e)
            } finally {
                importImageEnCours = false
            }
        }
    }

    private fun demarrerRealtime() {
        viewModelScope.launch {
            try {
                gestionnaireRealtime.connecter()
            } catch (e: Exception) {
                Log.e("TableauViewModel", "Échec connexion WebSocket au tableau $nomTableau", e)
            }
        }

        jobEnvoi = viewModelScope.launch {
            while (isActive) {
                delay(60L)
                // 1. Envoi des tracés en cours
                if (pointsEnAttente.isNotEmpty() && elementActuelId.isNotEmpty()) {
                    val lot = pointsEnAttente.toList()
                    pointsEnAttente.clear()
                    gestionnaireRealtime.envoyerPaquet(
                        PaquetTraitDirect(
                            traitId = elementActuelId,
                            auteurId = monUtilisateurId,
                            typeElement = outilSelectionne.typeBdd,
                            couleurHex = couleurSelectionneeHex,
                            epaisseur = epaisseurSelectionnee,
                            points = lot
                        )
                    )
                }
                // 2. Envoi des déplacements d'image/forme en cours
                val elDeplace = envoiDeplacementEnAttente
                if (elDeplace != null) {
                    envoiDeplacementEnAttente = null
                    gestionnaireRealtime.envoyerPaquet(
                        PaquetTraitDirect(
                            traitId = elDeplace.id,
                            auteurId = monUtilisateurId,
                            typeElement = elDeplace.typeElement,
                            couleurHex = elDeplace.couleurHex,
                            epaisseur = elDeplace.epaisseur,
                            points = elDeplace.points.map { listOf(it.x, it.y) },
                            urlImage = elDeplace.urlImage
                        )
                    )
                }
            }
        }
    }

    private fun viderElementsLocaux() {
        mesElements.clear()
        pointsEnCours.clear()
        elementsAutres.clear()
        pointsEnAttente.clear()
        elementActuelId = ""
        indexElementDeplace = null
        dernierPointDeplacement = null
    }

    private fun rassemblerTousLesElements(): List<ElementDessine> {
        return buildList {
            addAll(mesElements)
            addAll(
                elementsAutres.map { (id, el) ->
                    ElementDessine(
                        id = id,
                        typeElement = el.typeElement,
                        points = el.points.toList(),
                        couleurHex = el.couleurHex,
                        epaisseur = el.epaisseur,
                        urlImage = el.urlImage
                    )
                }
            )
            if (pointsEnCours.isNotEmpty() && estOutilDeTraceActif()) {
                add(
                    ElementDessine(
                        id = elementActuelId.ifEmpty { UUID.randomUUID().toString() },
                        typeElement = outilSelectionne.typeBdd,
                        points = pointsEnCours.toList(),
                        couleurHex = couleurSelectionneeHex,
                        epaisseur = epaisseurSelectionnee
                    )
                )
            }
        }.filter { it.points.isNotEmpty() }
    }

    private fun construireLignesBdd(): List<ElementTableauBdd> {
        val auteurActuel = authRepository.getUtilisateurActuelId()
        return rassemblerTousLesElements().mapIndexed { index, element ->
            ElementTableauBdd(
                tableauId = tableauId,
                auteurId = auteurActuel,
                typeElement = element.typeElement,
                couleurHex = element.couleurHex,
                epaisseur = element.epaisseur,
                zIndex = index,
                proprietes = ProprietesTraitBdd(
                    points = element.points.map { listOf(it.x, it.y) },
                    urlImage = element.urlImage
                )
            )
        }
    }

    // --- Actions de dessin & déplacement ---
    private fun estOutilDeTraceActif(): Boolean {
        return outilSelectionne == OutilDessin.CRAYON ||
                outilSelectionne == OutilDessin.RECTANGLE ||
                outilSelectionne == OutilDessin.CERCLE
    }

    fun demarrerForme(ratio: Offset) {
        if (outilSelectionne == OutilDessin.DEPLACER) {
            // Rapatrie d'abord les images des collaborateurs dans mesElements pour pouvoir aussi les bouger
            val idsAutresImages = elementsAutres.filter { it.value.typeElement == "image" }.keys.toList()
            idsAutresImages.forEach { idCollab ->
                elementsAutres.remove(idCollab)?.let { elCollab ->
                    mesElements.add(
                        ElementDessine(
                            id = idCollab,
                            typeElement = elCollab.typeElement,
                            points = elCollab.points.toList(),
                            couleurHex = elCollab.couleurHex,
                            epaisseur = elCollab.epaisseur,
                            urlImage = elCollab.urlImage
                        )
                    )
                }
            }

            // Cherche l'élément le plus au-dessus (en priorité les images, puis formes) sous le doigt
            val indexTrouve = mesElements.indexOfLast { el ->
                if (el.points.size < 2) false
                else if (el.typeElement == "image" || el.typeElement == "rectangle" || el.typeElement == "cercle") {
                    val minX = minOf(el.points[0].x, el.points[1].x) - 0.02f
                    val maxX = maxOf(el.points[0].x, el.points[1].x) + 0.02f
                    val minY = minOf(el.points[0].y, el.points[1].y) - 0.02f
                    val maxY = maxOf(el.points[0].y, el.points[1].y) + 0.02f
                    ratio.x in minX..maxX && ratio.y in minY..maxY
                } else {
                    false
                }
            }
            if (indexTrouve != -1) {
                indexElementDeplace = indexTrouve
                dernierPointDeplacement = ratio
                estAJour = false
            }
            return
        }

        if (!estOutilDeTraceActif()) return

        elementActuelId = UUID.randomUUID().toString()
        pointsEnCours.clear()

        if (outilSelectionne == OutilDessin.CRAYON) {
            pointsEnCours.add(ratio)
            pointsEnAttente.add(listOf(ratio.x, ratio.y))
        } else {
            pointsEnCours.add(ratio)
            pointsEnCours.add(ratio)
            pointsEnAttente.clear()
            pointsEnAttente.add(listOf(ratio.x, ratio.y))
            pointsEnAttente.add(listOf(ratio.x, ratio.y))
        }
        estAJour = false
    }

    fun mettreAJourForme(ratio: Offset) {
        if (outilSelectionne == OutilDessin.DEPLACER) {
            val idx = indexElementDeplace ?: return
            val precedent = dernierPointDeplacement ?: return
            if (idx !in mesElements.indices) return

            val dx = ratio.x - precedent.x
            val dy = ratio.y - precedent.y
            dernierPointDeplacement = ratio

            val el = mesElements[idx]
            val nouveauxPoints = el.points.map { pt ->
                Offset(
                    x = (pt.x + dx).coerceIn(0f, 1f),
                    y = (pt.y + dy).coerceIn(0f, 1f)
                )
            }
            val elMisAJour = el.copy(points = nouveauxPoints)
            mesElements[idx] = elMisAJour
            envoiDeplacementEnAttente = elMisAJour
            return
        }

        if (!estOutilDeTraceActif()) return

        if (outilSelectionne == OutilDessin.CRAYON) {
            val dernier = pointsEnCours.lastOrNull()
            if (dernier == null || hypot(ratio.x - dernier.x, ratio.y - dernier.y) >= 0.003f) {
                pointsEnCours.add(ratio)
                pointsEnAttente.add(listOf(ratio.x, ratio.y))
            }
        } else if (pointsEnCours.size >= 2) {
            val depart = pointsEnCours[0]
            val finActuelle = pointsEnCours[1]
            if (abs(ratio.x - finActuelle.x) >= 0.002f || abs(ratio.y - finActuelle.y) >= 0.002f) {
                pointsEnCours[1] = ratio
                pointsEnAttente.clear()
                pointsEnAttente.add(listOf(depart.x, depart.y))
                pointsEnAttente.add(listOf(ratio.x, ratio.y))
            }
        }
    }

    fun terminerForme() {
        if (outilSelectionne == OutilDessin.DEPLACER) {
            val idx = indexElementDeplace
            if (idx != null && idx in mesElements.indices) {
                val elFinal = mesElements[idx]
                viewModelScope.launch {
                    gestionnaireRealtime.envoyerPaquet(
                        PaquetTraitDirect(
                            traitId = elFinal.id,
                            auteurId = monUtilisateurId,
                            typeElement = elFinal.typeElement,
                            couleurHex = elFinal.couleurHex,
                            epaisseur = elFinal.epaisseur,
                            points = elFinal.points.map { listOf(it.x, it.y) },
                            urlImage = elFinal.urlImage,
                            estTermine = true
                        )
                    )
                }
            }
            indexElementDeplace = null
            dernierPointDeplacement = null
            envoiDeplacementEnAttente = null
            return
        }

        if (!estOutilDeTraceActif()) return

        val typeActuel = outilSelectionne.typeBdd
        val couleurActuelle = couleurSelectionneeHex
        val epaisseurActuelle = epaisseurSelectionnee
        val idFinal = elementActuelId

        if (pointsEnCours.isNotEmpty()) {
            mesElements.add(
                ElementDessine(
                    id = idFinal.ifEmpty { UUID.randomUUID().toString() },
                    typeElement = typeActuel,
                    points = pointsEnCours.toList(),
                    couleurHex = couleurActuelle,
                    epaisseur = epaisseurActuelle
                )
            )
        }

        val pointsFinaux = if (outilSelectionne == OutilDessin.CRAYON) {
            pointsEnAttente.toList()
        } else {
            pointsEnCours.map { listOf(it.x, it.y) }
        }

        pointsEnCours.clear()
        pointsEnAttente.clear()
        elementActuelId = ""

        if (pointsFinaux.isNotEmpty() && idFinal.isNotEmpty()) {
            viewModelScope.launch {
                gestionnaireRealtime.envoyerPaquet(
                    PaquetTraitDirect(
                        traitId = idFinal,
                        auteurId = monUtilisateurId,
                        typeElement = typeActuel,
                        couleurHex = couleurActuelle,
                        epaisseur = epaisseurActuelle,
                        points = pointsFinaux,
                        estTermine = true
                    )
                )
            }
        }
    }

    fun annulerFormeEnCours() {
        pointsEnCours.clear()
        pointsEnAttente.clear()
        elementActuelId = ""
        indexElementDeplace = null
        dernierPointDeplacement = null
        envoiDeplacementEnAttente = null
    }

    // --- Effacement & Confirmations ---
    fun demanderEffacementTableau() {
        if (mesElements.isNotEmpty() || elementsAutres.isNotEmpty()) {
            afficherConfirmationEffacement = true
        }
    }

    fun annulerEffacementTableau() {
        afficherConfirmationEffacement = false
    }

    fun confirmerEffacementTableau() {
        afficherConfirmationEffacement = false
        effacerTableau()
    }

    fun effacerTableau() {
        if (mesElements.isNotEmpty() || elementsAutres.isNotEmpty()) {
            viderElementsLocaux()
            estAJour = false
            viewModelScope.launch {
                gestionnaireRealtime.diffuserEffacementTableau()
            }
        }
    }

    fun tenterRetour(onRetourEffectif: () -> Unit) {
        if (estAJour) {
            onRetourEffectif()
        } else {
            afficherConfirmationQuitter = true
        }
    }

    fun annulerQuitter() {
        afficherConfirmationQuitter = false
    }

    fun confirmerQuitterSansSauvegarder(onRetourEffectif: () -> Unit) {
        afficherConfirmationQuitter = false
        onRetourEffectif()
    }

    fun sauvegarderTableauGlobal() {
        if (sauvegardeEnCours || estAJour) return
        sauvegardeEnCours = true
        erreurSauvegarde = null

        viewModelScope.launch {
            try {
                val lignesBdd = construireLignesBdd()
                tableauRepository.sauvegarderElementsTableau(tableauId, lignesBdd)
                estAJour = true
                gestionnaireRealtime.diffuserStatutSauvegarde(estAJour = true)
            } catch (e: Exception) {
                erreurSauvegarde = "Échec sauvegarde"
                Log.e("TableauViewModel", "Erreur lors de la sauvegarde BDD", e)
            } finally {
                sauvegardeEnCours = false
            }
        }
    }

    fun sauvegarderEtQuitter(onRetourEffectif: () -> Unit) {
        if (sauvegardeEnCours) return
        sauvegardeEnCours = true
        erreurSauvegarde = null
        viewModelScope.launch {
            try {
                val lignesBdd = construireLignesBdd()
                tableauRepository.sauvegarderElementsTableau(tableauId, lignesBdd)
                estAJour = true
                gestionnaireRealtime.diffuserStatutSauvegarde(estAJour = true)
                afficherConfirmationQuitter = false
                onRetourEffectif()
            } catch (e: Exception) {
                erreurSauvegarde = "Échec sauvegarde"
                Log.e("TableauViewModel", "Erreur lors de la sauvegarde avant de quitter", e)
            } finally {
                sauvegardeEnCours = false
            }
        }
    }

    // --- Gestion des collaborateurs ---
    fun ouvrirDialogueCollaborateurs() {
        afficherDialogueCollaborateurs = true
        chargerCollaborateurs()
    }

    fun fermerDialogueCollaborateurs() {
        afficherDialogueCollaborateurs = false
    }

    fun chargerCollaborateurs() {
        chargementCollaborateurs = true
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                val profils = tableauRepository.recupererTousLesProfils()
                val collaborateurs = tableauRepository.recupererCollaborateurs(tableauId)

                tousLesProfils = profils
                membresActuels.clear()
                collaborateurs.forEach { c ->
                    membresActuels[c.utilisateurId] = c.role
                }
            } catch (e: Exception) {
                messageErreurCollaborateurs = "Impossible de charger les utilisateurs."
                Log.e("TableauViewModel", "Erreur chargement collaborateurs", e)
            } finally {
                chargementCollaborateurs = false
            }
        }
    }

    fun ajouterCollaborateur(profilId: String) {
        actionCollaborateurEnCoursId = profilId
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                tableauRepository.ajouterCollaborateur(tableauId, profilId, "editeur")
                membresActuels[profilId] = "editeur"
            } catch (e: Exception) {
                messageErreurCollaborateurs = "Seul le propriétaire peut ajouter des membres."
            } finally {
                actionCollaborateurEnCoursId = null
            }
        }
    }

    fun retirerCollaborateur(profilId: String) {
        actionCollaborateurEnCoursId = profilId
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                tableauRepository.retirerCollaborateur(tableauId, profilId)
                membresActuels.remove(profilId)
            } catch (e: Exception) {
                messageErreurCollaborateurs = "Seul le propriétaire peut retirer un accès."
            } finally {
                actionCollaborateurEnCoursId = null
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        jobEnvoi?.cancel()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                gestionnaireRealtime.deconnecter()
            } catch (_: Exception) { }
        }
    }

    companion object {
        fun provideFactory(tableauId: String, nomTableau: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TableauViewModel(tableauId = tableauId, nomTableau = nomTableau) as T
                }
            }
    }
}