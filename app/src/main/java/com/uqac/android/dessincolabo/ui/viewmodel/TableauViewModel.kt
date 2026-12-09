package com.uqac.android.dessincolabo.ui.viewmodel

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.uqac.android.dessincolabo.data.ElementCollaborateurEnCours
import com.uqac.android.dessincolabo.data.ElementDessine
import com.uqac.android.dessincolabo.data.ModeModificationElement
import com.uqac.android.dessincolabo.data.OptionsOutilsTableau
import com.uqac.android.dessincolabo.data.OutilDessin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot

class TableauViewModel(
    val tableauId: String,
    val nomTableau: String,
    private val tableauRepository: TableauRepository = TableauRepository(),
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    companion object {
        private const val TAG = "TableauViewModel"

        fun provideFactory(tableauId: String, nomTableau: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TableauViewModel(tableauId = tableauId, nomTableau = nomTableau) as T
                }
            }
    }

    val monUtilisateurId: String = authRepository.getUtilisateurActuelId() ?: UUID.randomUUID().toString()

    // --- Outils & style ---
    var outilSelectionne by mutableStateOf(OutilDessin.CRAYON)
        private set
    var couleurSelectionneeHex by mutableStateOf(OptionsOutilsTableau.couleurs.first())
        private set
    var epaisseurSelectionnee by mutableStateOf(8f)
        private set

    fun selectionnerOutil(outil: OutilDessin) { outilSelectionne = outil }
    fun selectionnerCouleur(hex: String) { couleurSelectionneeHex = hex }
    fun selectionnerEpaisseur(epaisseur: Float) { epaisseurSelectionnee = epaisseur }

    // --- États de sauvegarde & import ---
    var estAJour by mutableStateOf(true)
        private set
    var sauvegardeEnCours by mutableStateOf(false)
        private set
    var erreurSauvegarde by mutableStateOf<String?>(null)
        private set
    var importImageEnCours by mutableStateOf(false)
        private set

    // --- Éléments graphiques ---
    val mesElements = mutableStateListOf<ElementDessine>()
    val pointsEnCours = mutableStateListOf<Offset>()
    val elementsAutres = mutableStateMapOf<String, ElementCollaborateurEnCours>()

    var indexElementDeplace by mutableStateOf<Int?>(null)
        private set

    var indexElementActif by mutableStateOf<Int?>(null)
        private set

    private var modeModification = ModeModificationElement.AUCUN
    private var dernierPointDeplacement: Offset? = null
    private var envoiDeplacementEnAttente: ElementDessine? = null

    private val pointsEnAttente = mutableListOf<List<Float>>()
    private var elementActuelId = ""
    private var etatInitialSynchronise = false
    private var jobEnvoi: Job? = null

    // --- Dialogues ---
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
    var afficherConfirmationEffacement by mutableStateOf(false)
        private set
    var afficherConfirmationQuitter by mutableStateOf(false)
        private set

    private val gestionnaireRealtime = GestionnaireRealtime(
        tableauId = tableauId,
        nomTableau = nomTableau,
        monUtilisateurId = monUtilisateurId,
        scope = viewModelScope,
        onPaquetRecu = ::traiterPaquetRealtime,
        onStatutSauvegardeRecu = { nouveauStatut ->
            estAJour = nouveauStatut
            erreurSauvegarde = null
        },
        onEffacementRecu = {
            viderElementsLocaux()
            estAJour = false
        },
        onSuppressionElementRecue = { elementId ->
            supprimerElementLocalement(elementId)
        },
        onDemandeEtatInitialRecue = { _ -> envoyerEtatSiNonAJour() },
        onEtatInitialCompletRecu = { etat -> appliquerEtatInitialComplet(etat) }
    )

    init {
        chargerElementsInitiaux()
        demarrerRealtime()
    }

    // =========================================================================
    // Chargement, Realtime & Sauvegarde
    // =========================================================================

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
                Log.e(TAG, "Erreur chargement BDD pour tableau=$tableauId", e)
            }
        }
    }

    private fun demarrerRealtime() {
        viewModelScope.launch {
            try {
                gestionnaireRealtime.connecter()
            } catch (e: Exception) {
                Log.e(TAG, "Échec connexion WebSocket tableau=$nomTableau", e)
            }
        }
        jobEnvoi = viewModelScope.launch {
            while (isActive) {
                delay(60L)
                flusherEnvoisTempsReel()
            }
        }
    }

    private suspend fun flusherEnvoisTempsReel() {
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

    private fun traiterPaquetRealtime(paquet: PaquetTraitDirect) {
        val indexLocal = mesElements.indexOfFirst { it.id == paquet.traitId }
        if (indexLocal != -1) {
            val nouveauxPoints = paquet.points.mapNotNull { coord ->
                if (coord.size == 2) Offset(coord[0], coord[1]) else null
            }
            if (nouveauxPoints.isNotEmpty()) {
                mesElements[indexLocal] = mesElements[indexLocal].copy(points = nouveauxPoints)
            }
            estAJour = false
            return
        }

        val existant = elementsAutres[paquet.traitId]
        val elementCollab = if (existant == null) {
            ElementCollaborateurEnCours(
                typeElement = paquet.typeElement,
                couleurHex = paquet.couleurHex,
                epaisseur = paquet.epaisseur,
                urlImage = paquet.urlImage
            ).also { elementsAutres[paquet.traitId] = it }
        } else if (paquet.urlImage != null && existant.urlImage == null) {
            ElementCollaborateurEnCours(
                typeElement = paquet.typeElement,
                points = existant.points,
                couleurHex = paquet.couleurHex,
                epaisseur = paquet.epaisseur,
                urlImage = paquet.urlImage
            ).also { elementsAutres[paquet.traitId] = it }
        } else {
            existant
        }

        val estFormeFermee = paquet.typeElement in listOf("rectangle", "cercle", "image")
        if (estFormeFermee) elementCollab.points.clear()

        paquet.points.forEach { coord ->
            if (coord.size == 2) elementCollab.points.add(Offset(coord[0], coord[1]))
        }
        estAJour = false
    }

    private fun envoyerEtatSiNonAJour() {
        if (estAJour) return
        val traits = rassemblerTousLesElements().map { el -> el.points.map { listOf(it.x, it.y) } }
        viewModelScope.launch {
            gestionnaireRealtime.envoyerEtatInitialComplet(
                PaquetEtatInitialComplet(
                    expediteurId = monUtilisateurId,
                    estAJour = false,
                    traits = traits
                )
            )
        }
    }

    private fun appliquerEtatInitialComplet(etat: PaquetEtatInitialComplet) {
        if (etatInitialSynchronise || !estAJour) return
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

    fun sauvegarderTableauGlobal() {
        if (sauvegardeEnCours || estAJour) return
        executerSauvegarde(onSucces = {})
    }

    fun sauvegarderEtQuitter(onRetourEffectif: () -> Unit) {
        if (sauvegardeEnCours) return
        executerSauvegarde {
            afficherConfirmationQuitter = false
            onRetourEffectif()
        }
    }

    private fun executerSauvegarde(onSucces: () -> Unit) {
        sauvegardeEnCours = true
        erreurSauvegarde = null
        viewModelScope.launch {
            try {
                tableauRepository.sauvegarderElementsTableau(tableauId, construireLignesBdd())
                estAJour = true
                gestionnaireRealtime.diffuserStatutSauvegarde(estAJour = true)
                onSucces()
            } catch (e: Exception) {
                erreurSauvegarde = "Échec sauvegarde"
                Log.e(TAG, "Erreur sauvegarde tableau=$tableauId", e)
            } finally {
                sauvegardeEnCours = false
            }
        }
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

    // =========================================================================
    // Images & Dessin / Déplacement
    // =========================================================================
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
                val coinsDefaut = listOf(Offset(0.18f, 0.18f), Offset(0.45f, 0.42f))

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
                Log.e(TAG, "Erreur upload image tableau=$tableauId", e)
            } finally {
                importImageEnCours = false
            }
        }
    }

    private fun estOutilDeTraceActif(): Boolean =
        outilSelectionne in listOf(OutilDessin.CRAYON, OutilDessin.RECTANGLE, OutilDessin.CERCLE)

    fun demarrerForme(ratio: Offset) {
        if (outilSelectionne == OutilDessin.GOMME) {
            gommerAuPoint(ratio)
            return
        }
        if (outilSelectionne == OutilDessin.DEPLACER) {
            demarrerModificationElement(ratio)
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
        if (outilSelectionne == OutilDessin.GOMME) {
            gommerAuPoint(ratio)
            return
        }
        if (outilSelectionne == OutilDessin.DEPLACER) {
            mettreAJourModificationElement(ratio)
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
            terminerModificationElement()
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

        annulerFormeEnCours()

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
        indexElementActif = null
        modeModification = ModeModificationElement.AUCUN
        dernierPointDeplacement = null
        envoiDeplacementEnAttente = null
    }

    private fun demarrerModificationElement(ratio: Offset) {
        elementsAutres.filter { it.value.typeElement == "image" }.keys.toList().forEach { idCollab ->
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

        // 1. Vérifie d'abord si le doigt saisit la poignée bas-droite d'une image
        val indexPoignee = mesElements.indexOfLast { el ->
            el.typeElement == "image" && el.points.size >= 2 && run {
                val maxX = maxOf(el.points[0].x, el.points[1].x)
                val maxY = maxOf(el.points[0].y, el.points[1].y)
                hypot(ratio.x - maxX, ratio.y - maxY) <= 0.045f
            }
        }
        if (indexPoignee != -1) {
            indexElementActif = indexPoignee
            modeModification = ModeModificationElement.REDIMENSIONNER
            dernierPointDeplacement = ratio
            estAJour = false
            return
        }

        // 2. Sinon, vérifie si le doigt est à l'intérieur d'une image ou forme pour la déplacer
        val indexTrouve = mesElements.indexOfLast { el ->
            el.points.size >= 2 && el.typeElement in listOf("image", "rectangle", "cercle") && run {
                val minX = minOf(el.points[0].x, el.points[1].x) - 0.02f
                val maxX = maxOf(el.points[0].x, el.points[1].x) + 0.02f
                val minY = minOf(el.points[0].y, el.points[1].y) - 0.02f
                val maxY = maxOf(el.points[0].y, el.points[1].y) + 0.02f
                ratio.x in minX..maxX && ratio.y in minY..maxY
            }
        }
        if (indexTrouve != -1) {
            indexElementActif = indexTrouve
            modeModification = ModeModificationElement.DEPLACER
            dernierPointDeplacement = ratio
            estAJour = false
        }
    }

    private fun mettreAJourModificationElement(ratio: Offset) {
        val idx = indexElementActif ?: return
        val precedent = dernierPointDeplacement ?: return
        if (idx !in mesElements.indices) return

        val dx = ratio.x - precedent.x
        val dy = ratio.y - precedent.y
        dernierPointDeplacement = ratio

        val el = mesElements[idx]
        val nouveauxPoints = when (modeModification) {
            ModeModificationElement.REDIMENSIONNER -> {
                val p0 = el.points[0]
                val p1 = el.points[1]
                val gauche = minOf(p0.x, p1.x)
                val haut = minOf(p0.y, p1.y)
                val droite = (maxOf(p0.x, p1.x) + dx).coerceIn(gauche + 0.06f, 1f)
                val bas = (maxOf(p0.y, p1.y) + dy).coerceIn(haut + 0.06f, 1f)
                listOf(Offset(gauche, haut), Offset(droite, bas))
            }
            ModeModificationElement.DEPLACER -> {
                el.points.map { pt ->
                    Offset((pt.x + dx).coerceIn(0f, 1f), (pt.y + dy).coerceIn(0f, 1f))
                }
            }
            ModeModificationElement.AUCUN -> return
        }

        val elMisAJour = el.copy(points = nouveauxPoints)
        mesElements[idx] = elMisAJour
        envoiDeplacementEnAttente = elMisAJour
    }

    private fun terminerModificationElement() {
        val idx = indexElementActif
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
        indexElementActif = null
        modeModification = ModeModificationElement.AUCUN
        dernierPointDeplacement = null
        envoiDeplacementEnAttente = null
    }
    // =========================================================================
    // Effacement, Navigation & Collaborateurs
    // =========================================================================

    fun demanderEffacementTableau() {
        if (mesElements.isNotEmpty() || elementsAutres.isNotEmpty()) {
            afficherConfirmationEffacement = true
        }
    }

    fun annulerEffacementTableau() { afficherConfirmationEffacement = false }

    fun confirmerEffacementTableau() {
        afficherConfirmationEffacement = false
        effacerTableau()
    }

    fun effacerTableau() {
        if (mesElements.isNotEmpty() || elementsAutres.isNotEmpty()) {
            viderElementsLocaux()
            estAJour = false
            viewModelScope.launch { gestionnaireRealtime.diffuserEffacementTableau() }
        }
    }

    fun tenterRetour(onRetourEffectif: () -> Unit) {
        if (estAJour) onRetourEffectif() else afficherConfirmationQuitter = true
    }

    fun annulerQuitter() { afficherConfirmationQuitter = false }

    fun confirmerQuitterSansSauvegarder(onRetourEffectif: () -> Unit) {
        afficherConfirmationQuitter = false
        onRetourEffectif()
    }

    fun ouvrirDialogueCollaborateurs() {
        afficherDialogueCollaborateurs = true
        chargerCollaborateurs()
    }

    fun fermerDialogueCollaborateurs() { afficherDialogueCollaborateurs = false }

    fun chargerCollaborateurs() {
        chargementCollaborateurs = true
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                val profils = tableauRepository.recupererTousLesProfils()
                val collaborateurs = tableauRepository.recupererCollaborateurs(tableauId)
                tousLesProfils = profils
                membresActuels.clear()
                collaborateurs.forEach { membresActuels[it.utilisateurId] = it.role }
            } catch (e: Exception) {
                messageErreurCollaborateurs = "Impossible de charger les utilisateurs."
                Log.e(TAG, "Erreur chargement collaborateurs", e)
            } finally {
                chargementCollaborateurs = false
            }
        }
    }

    fun ajouterCollaborateur(profilId: String) {
        executerActionCollaborateur(profilId, "Seul le propriétaire peut ajouter des membres.") {
            tableauRepository.ajouterCollaborateur(tableauId, profilId, "editeur")
            membresActuels[profilId] = "editeur"
        }
    }

    fun retirerCollaborateur(profilId: String) {
        executerActionCollaborateur(profilId, "Seul le propriétaire peut retirer un accès.") {
            tableauRepository.retirerCollaborateur(tableauId, profilId)
            membresActuels.remove(profilId)
        }
    }

    private fun executerActionCollaborateur(
        profilId: String,
        messageRefus: String,
        action: suspend () -> Unit
    ) {
        actionCollaborateurEnCoursId = profilId
        messageErreurCollaborateurs = null
        viewModelScope.launch {
            try {
                action()
            } catch (_: Exception) {
                messageErreurCollaborateurs = messageRefus
            } finally {
                actionCollaborateurEnCoursId = null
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

    private fun rassemblerTousLesElements(): List<ElementDessine> = buildList {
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

    override fun onCleared() {
        super.onCleared()
        jobEnvoi?.cancel()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                gestionnaireRealtime.deconnecter()
            } catch (_: Exception) { }
        }
    }

    private fun supprimerElementLocalement(elementId: String) {
        val retireLocal = mesElements.removeAll { it.id == elementId }
        val retireCollab = elementsAutres.remove(elementId) != null
        if (retireLocal || retireCollab) {
            estAJour = false
        }
    }

    private fun gommerAuPoint(ratio: Offset) {
        // 1. Chercher d'abord dans mesElements (du plus récent au plus ancien)
        val cibleLocale = mesElements.asReversed().firstOrNull { el ->
            toucheElement(ratio, el.typeElement, el.points)
        }
        if (cibleLocale != null) {
            mesElements.remove(cibleLocale)
            estAJour = false
            viewModelScope.launch {
                gestionnaireRealtime.diffuserSuppressionElement(cibleLocale.id)
            }
            return
        }

        // 2. Sinon chercher dans elementsAutres (clé de la map = traitId / elementId)
        val cibleCollabEntry = elementsAutres.entries.toList().asReversed().firstOrNull { (_, el) ->
            toucheElement(ratio, el.typeElement, el.points)
        }
        if (cibleCollabEntry != null) {
            val idASupprimer = cibleCollabEntry.key
            elementsAutres.remove(idASupprimer)
            estAJour = false
            viewModelScope.launch {
                gestionnaireRealtime.diffuserSuppressionElement(idASupprimer)
            }
        }
    }

    private fun toucheElement(point: Offset, typeElement: String, points: List<Offset>): Boolean {
        if (points.isEmpty()) return false
        val marge = 0.02f

        return when (typeElement) {
            "rectangle", "image" -> {
                if (points.size < 2) return false
                val minX = minOf(points[0].x, points[1].x) - marge
                val maxX = maxOf(points[0].x, points[1].x) + marge
                val minY = minOf(points[0].y, points[1].y) - marge
                val maxY = maxOf(points[0].y, points[1].y) + marge
                point.x in minX..maxX && point.y in minY..maxY
            }
            "cercle" -> {
                if (points.size < 2) return false
                val cx = (points[0].x + points[1].x) / 2f
                val cy = (points[0].y + points[1].y) / 2f
                val rx = (abs(points[1].x - points[0].x) / 2f + marge).coerceAtLeast(0.01f)
                val ry = (abs(points[1].y - points[0].y) / 2f + marge).coerceAtLeast(0.01f)
                val dx = (point.x - cx) / rx
                val dy = (point.y - cy) / ry
                (dx * dx + dy * dy) <= 1.0f
            }
            else -> {
                // Trait à main levée (crayon)
                if (points.size == 1) {
                    return hypot(point.x - points[0].x, point.y - points[0].y) <= marge
                }
                for (i in 0 until points.size - 1) {
                    if (distancePointSegment(point, points[i], points[i + 1]) <= marge) {
                        return true
                    }
                }
                false
            }
        }
    }

    private fun distancePointSegment(p: Offset, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val longueurCarree = dx * dx + dy * dy
        if (longueurCarree == 0f) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / longueurCarree).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return hypot(p.x - projX, p.y - projY)
    }
}