# Tableau Collaboratif (DessinColabo)

Application Android de tableau blanc collaboratif en temps réel développée en **Kotlin** avec **Jetpack Compose** et **Supabase** (`com.uqac.android.dessincolabo`). Elle permet à plusieurs utilisateurs authentifiés de créer des tableaux partagés, de dessiner simultanément, d'importer et manipuler des images, et de sauvegarder leur travail dans le cloud.

---

## Fonctionnalités principales

### Authentification et gestion de session
* **Inscription et connexion** par adresse courriel et mot de passe (`EcranConnexion`, `ConnexionViewModel`).
* **Redirection automatique** selon l'état de la session Supabase (`SessionStatus.Authenticated` / `NotAuthenticated`) gérée dans `AppNavigation`.
* **Déconnexion** rapide depuis l'écran d'accueil.

### Gestion des tableaux
* **Grille des tableaux** (`EcranAccueil`, `AccueilViewModel`) affichant un aperçu visuel, la date de dernière modification et les avatars des collaborateurs.
* **Création de nouveaux tableaux** collaboratifs via une boîte de dialogue dédiée.
* **Actualisation** manuelle de la liste des tableaux.

### Dessin et édition sur grand canva
* **Surface étendue** plus grande que l'écran (`LARGEUR_TABLEAU_FACTEUR = 2.0f`, `HAUTEUR_TABLEAU_FACTEUR = 1.5f`) avec grille légère et contour de délimitation.
* **Caméra interactive** : zoom (`0.35x` à `4.0x`) et panoramique à deux doigts, avec bouton flottant **« Recentrer »** dès que la vue est modifiée (`EtatCameraTableau`).
* **Panneau d'outils flottant** (`PanneauOutilsFlottant`) proposant :
  * **Crayon** (tracé libre lissé par courbes quadratiques)
  * **Rectangle** et **Rond** (formes géométriques)
  * **Bouger** (`OutilDessin.DEPLACER`) : déplacement des formes et images, ainsi que redimensionnement des images via une poignée dédiée en bas à droite
  * **Image** : sélection depuis la galerie Android (`PickVisualMedia`), compression JPEG (80 %), téléversement sur Supabase Storage (`images_tableaux`) et affichage avec mise en cache mémoire (`ImageBitmap`)
* **Personnalisation** : 6 couleurs prédéfinies et 4 épaisseurs de trait (`OptionsOutilsTableau`).

### Collaboration en temps réel et sauvegarde
* **Synchronisation temps réel** via **Supabase Realtime (Broadcast)** sur un canal dédié par tableau (`tableau_<tableauId>`), avec envoi par lots toutes les 60 ms (`GestionnaireRealtime`, `TableauViewModel`).
* **Récupération de l'état initial** : lorsqu'un collaborateur rejoint un tableau non sauvegardé, il demande automatiquement l'état courant (`demande_etat_initial` / `etat_initial_complet`).
* **Sauvegarde globale en base de données** avec indicateur de statut dans la barre supérieure (*À jour*, *Modifications non enregistrées*, *Enregistrement...*) et synchronisation du statut auprès des autres participants.
* **Protection contre la perte de données** : boîte de dialogue de confirmation avant de quitter un tableau contenant des modifications non enregistrées (`DialogueConfirmationQuitter`) et confirmation avant l'effacement complet du tableau (`DialogueConfirmationEffacement`).
* **Gestion des collaborateurs** : ajout et retrait de membres (`editeur`) sur un tableau directement depuis l'interface.

---

## Architecture du projet

Le projet suit une architecture **MVVM (Model-View-ViewModel)** avec une séparation claire entre l'interface Compose, l'état/logique métier, les modèles de données et la couche réseau.

```text
com.uqac.android.dessincolabo
├── data/
│   ├── ModelesBdd.kt           # Modèles sérialisables pour la BDD et les paquets d'état
│   ├── ModelesRealtime.kt      # PaquetTraitDirect pour les échanges temps réel
│   ├── TableauApercu.kt        # Modèle d'aperçu d'un tableau sur l'accueil
│   └── TableauUiState.kt       # États UI, outils, constantes de taille, options de style
├── network/
│   ├── GestionnaireRealtime.kt # Connexion WebSocket/Broadcast Supabase par tableau
│   └── SupabaseManager.kt      # Configuration du client Supabase
├── repository/
│   ├── AuthRepository.kt       # Authentification et suivi de session
│   └── TableauRepository.kt    # CRUD tableaux, éléments, collaborateurs et upload d'images
└── ui/
    ├── ecrans/
    │   ├── EcranConnexion.kt   # Écran de connexion / inscription
    │   ├── EcranAccueil.kt     # Liste des tableaux et création
    │   └── EcranTableau.kt     # Écran principal d'édition collaborative
    ├── navigation/
    │   └── AppNavigation.kt    # Graphe de navigation (Connexion -> Accueil -> Tableau)
    ├── tableau/
    │   ├── TableauCanvas.kt    # Rendu du canva, caméra, gestes tactiles et cache d'images
    │   ├── PanneauOutilsFlottant.kt # FAB et sélecteurs d'outils, épaisseurs et couleurs
    │   └── DialoguesTableau.kt # Modales de confirmation et badge d'importation d'image
    └── viewmodel/
        ├── ConnexionViewModel.kt
        ├── AccueilViewModel.kt
        └── TableauViewModel.kt
```

---

## Fonctionnement technique clé

### Coordonnées normalisées
Tous les éléments (`trait`, `rectangle`, `cercle`, `image`) sont stockés et transmis avec des coordonnées normalisées entre `0f` et `1f` par rapport aux dimensions totales du tableau. Cela garantit un rendu cohérent sur tous les formats d'écrans Android, indépendamment de la résolution ou du niveau de zoom.

### Événements Realtime (`GestionnaireRealtime`)
Chaque tableau utilise un canal Broadcast nommé `tableau_<tableauId>` qui relaie les événements suivants :
* `trait_direct` : envoi progressif des points, formes, images et déplacements.
* `etat_sauvegarde` : notification lorsque le tableau est sauvegardé en base de données.
* `effacer_tableau` : réinitialisation du canva chez tous les participants connectés.
* `demande_etat_initial` / `etat_initial_complet` : synchronisation des modifications en cours pour un nouvel arrivant.

### Stockage des images
Les images importées sont compressées en JPEG puis envoyées dans le bucket Supabase Storage **`images_tableaux`** sous le chemin `<tableauId>/<UUID>.jpg`. L'URL publique générée est ensuite enregistrée dans `proprietes.url_image` et diffusée aux collaborateurs.

---

## Stack technique

* **Langage :** Kotlin
* **UI :** Jetpack Compose, Material Design 3
* **Navigation :** Navigation Compose
* **Asynchronisme :** Kotlin Coroutines & Flow
* **Sérialisation :** Kotlinx Serialization
* **Backend / BaaS :** Supabase (Auth, PostgREST, Realtime Broadcast, Storage)

