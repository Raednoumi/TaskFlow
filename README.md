# TaskFlow

Application mobile Android de gestion des tâches, du temps et de la productivité, réalisée en binôme dans le cadre du module Développement Android (3ᵉ année Business Information Systems — ISG Tunis, 2026).

## Fonctionnalités principales

- **Authentification & rôles (Firebase Authentication)** : inscription, connexion, déconnexion, réinitialisation du mot de passe, persistance de session et séparation sécurisée des rôles `USER` et `ADMIN` (aucune auto-élévation côté client ; aucun mot de passe stocké localement ou dans Firestore).
- **Profil & administration** : modification du nom et des préférences de notification (`ProfileActivity`), espace `AdminActivity` réservé au rôle `ADMIN` (gestion des utilisateurs autorisés et catégories communes).
- **Gestion des tâches (CRUD complet)** : création, édition, suppression logique, changement de statut (`TODO`, `IN_PROGRESS`, `COMPLETED`), priorité, catégorie, échéance, recherche, filtrage et tri.
- **Tableau de bord, calendrier & statistiques** : vue synthétique du jour avec `ProgressBar`, priorisation des tâches (`TaskRecommender`), calendrier dynamique et statistiques de productivité.
- **Chronomètre Pomodoro** : sessions de concentration liées aux tâches avec pause/reprise et enregistrement transactionnel sans doublon (`focusedMinutes`).
- **Stockage Offline-First & synchronisation** : base locale **Room (SQLite)** comme source de vérité, synchronisation bidirectionnelle avec **Cloud Firestore** planifiée par **WorkManager** (gestion hors ligne et file `pending_sync`).
- **Localisation GPS & intents implicites** : association d'une position GPS à une tâche, ouverture sur carte externe et partage via `ACTION_SEND`.
- **Multimédia local** : prise de photo et enregistrement/lecture de notes vocales stockés dans l'espace interne via `FileProvider` (sans service de stockage payant ; les URI restent locales à l'appareil).
- **Notifications & rappels locaux** : rappel programmé 15 min avant l'échéance via `AlarmManager` et `BroadcastReceiver`, notification de fin de session Pomodoro et demande d'autorisation `POST_NOTIFICATIONS` (Android 13+).

## Stack technique

- **Langage & UI** : Java 11, XML, Material Design 3, ViewBinding, RecyclerView, MVVM simplifiée
- **Configuration Android** : `applicationId` = `com.isg.taskflow`, `minSdk` = 26, `compileSdk` = 37, `targetSdk` = 37, `versionName` = `1.0`
- **Persistance & tâches de fond** : Room (SQLite), WorkManager
- **Backend** : Firebase Authentication, Firebase Firestore
- **Injection de dépendances** : `core.di.AppContainer` (initialisé dans `TaskFlowApp`)

## Organisation du projet (`com.isg.taskflow`)

| Package | Rôle |
| :--- | :--- |
| `core.model`, `core.contract`, `core.di` | Modèles partagés (`Task`, `User`, `FocusSession`), interfaces et `AppContainer` |
| `ui.main`, `ui.dashboard`, `ui.tasks`, `ui.calendar`, `ui.focus`, `ui.statistics`, `ui.location`, `util.productivity` | Interfaces principales, navigation, Pomodoro, statistiques, GPS et partage (Student 1) |
| `ui.auth`, `ui.profile`, `ui.admin` | Authentification, profil, préférences et administration (Student 2) |
| `data.local`, `data.remote`, `data.repository`, `service.sync` | Room, sources Firebase, implémentations réelles des repositories et synchronisation WorkManager (Student 2) |
| `service.notification`, `service.media` | `AndroidReminderService`, `ReminderReceiver` et `AndroidMediaService` (Student 2) |
| `app/src/debug/` | Activités de test isolées pour le développement (automatiquement exclues du build `release`) |

## Lancer le projet depuis les sources

1. Ouvrir le dossier `TaskFlow` dans **Android Studio** et synchroniser Gradle.
2. Placer le fichier **`google-services.json`** du projet Firebase dans `app/` *(exclu volontairement de GitHub via `.gitignore`)*.
3. Vérifier la compilation et les tests unitaires :
   ```powershell
   .\gradlew.bat assembleDebug testDebugUnitTest
   ```
4. **Build de livraison (APK `release`)** : via Android Studio (**Build > Generate Signed App Bundle or APK > APK**), les écrans de test de `app/src/debug/` sont automatiquement exclus.
5. Créer un compte standard (`USER`) depuis l'écran d'inscription au premier lancement.

## Branches Git

- `main` : version stable finale prête pour l'évaluation
- `feature/student1-ui` : développement UI, Pomodoro, statistiques, GPS et partage
- `feature/student2-data` : authentification, rôles, Room, Firestore, synchronisation, notifications et multimédia
- `integration/student1-student2` : branche d'intégration et de validation finale

## Remarques techniques

- Les photos et notes vocales sont sauvegardées localement sur l'appareil (via `FileProvider`) afin d'éviter l'activation de services cloud payants ; une synchronisation inter-appareils ne transfère pas ces fichiers binaires.
- Les clés de signature (`*.jks`, `*.keystore`, `keystore.properties`) et `google-services.json` sont exclus du dépôt via `.gitignore`.
- La classe `TaskFlowApp` initialise `AppContainer` avant l'ouverture de `LoginActivity` (`LAUNCHER`).