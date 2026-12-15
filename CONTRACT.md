# TaskFlow · Contrat technique du binôme

**Version 1.0 • Android • ISG Tunis**  
À placer à la racine du dépôt, à côté de `settings.gradle` ou `settings.gradle.kts`. Donnez ce même fichier et `Bareme2026.pdf` à vos deux conversations Claude.

**Premier objectif commun** — Créer « Réviser Java EE » depuis le même écran, d’abord en mémoire, puis dans SQLite. Après le passage à SQLite, la tâche doit rester visible au redémarrage avec le même compte.

بالتونسي، الزوز تتفاهموا من الأول على أسماء الدوال وشنوّة تاخو وترجّع كل دالة. الأوّل يجرّب الواجهة بمعطيات مؤقّتة، والثاني يجرّب التخزين وحدو. وقت تربطوا الخدمتين، تبدّلوا مصدر المعطيات والواجهة تبقى هي بيدها.

## 1. Démarrage commun

1. **Étudiant 1 (E1)** crée une seule application `TaskFlow` dans Android Studio avec Empty Views Activity, Java, XML, package et applicationId `com.isg.taskflow`, minSdk 26, Material 3, ViewBinding et MVVM simplifiée. Conserver le Gradle Wrapper et les versions du projet commun.
2. **En parallèle, E2** vérifie son environnement, prépare Firebase avec le même applicationId, dessine les tables Room et prépare ses cas de test. Un seul projet Firebase pour le binôme.
3. **E1** ajoute ce document, les neuf fichiers Java des sections 3 et 4, puis un écran minimal exécutable sans Firebase. Il vérifie la compilation et publie cette base sur `main`. **E2** clone ce dépôt et vérifie que la même version démarre.
4. Chacun crée sa branche depuis ce même commit. Depuis la racine du projet dans PowerShell, exécuter uniquement la commande de son rôle.

| Rôle | Commande à exécuter une fois |
|---|---|
| E1 | `git switch -c feature/student1-ui` |
| E2 | `git switch -c feature/student2-data` |

Après chaque petite fonctionnalité, vérifier `git status`, sélectionner les fichiers voulus dans Android Studio, faire un commit puis lancer `git push -u origin HEAD`. Ouvrir une pull request vers `main` pour chaque intégration. Après fusion, faire `git fetch origin` puis `git merge origin/main` sur sa branche avec un dossier de travail propre.

## 2. Qui modifie quoi ?

Tous les packages ci-dessous sont relatifs à `com.isg.taskflow`. Le code est en anglais et les textes de l’application en français.

| Responsable | Packages et ressources | Travail |
|---|---|---|
| E1 | `ui.main`, `ui.dashboard`, `ui.tasks`, `ui.calendar`, `adapter`, `mock` | Navigation, écrans CRUD, catégories, tri, recherche, filtres et calendrier |
| E1 | `ui.focus`, `ui.statistics`, `ui.location`, `util.productivity` | Pomodoro, ProgressBar, statistiques, recommandation, GPS, carte et partage |
| E2 | `ui.auth`, `ui.profile`, `ui.admin` | Inscription, connexion, réinitialisation du mot de passe, profil, rôles et administration |
| E2 | `data.local`, `data.remote`, `data.repository`, `service.sync` | Room, Firestore, synchronisation et implémentations réelles |
| E2 | `service.notification`, `service.media`, `debug.student2` | Rappels, notifications, photos, audio et écrans de test dans `src/debug` |

- E1 utilise le préfixe `s1_` et E2 `s2_` pour les ressources spécifiques. Exemple : `s1_fragment_tasks.xml` et `s2_activity_login.xml`. Séparer les textes dans `values/s1_strings.xml` et `values/s2_strings.xml`.
- E1 maintient le thème `common_`, la navigation principale et `core.di.AppContainer`. Couleurs proposées : indigo `#4F46E5`, turquoise `#14B8A6`, fond `#F8FAFC`, texte `#0F172A`.
- E2 regroupe les changements Gradle, Firebase et manifeste dans de petites pull requests communes. E1 lui indique les permissions et écrans nécessaires. Fusionner ces changements tôt.
- Toute modification de `core.model` ou `core.contract` se décide à deux. Modifier le document et les fichiers Java dans la même pull request, puis mettre à jour les deux branches. En cas d’écart, comparer les versions avant de coder.

## 3. Les trois modèles Java

E1 crée chaque fichier **une seule fois** dans `app/src/main/java/com/isg/taskflow/core/model/`. Pour débuter, on utilise des champs publics et un constructeur vide. E2 garde les annotations Room dans ses propres entités et convertit les données vers ces modèles.

### Task.java

```java
package com.isg.taskflow.core.model;

public class Task {
    public String id, userId, title, description, category, priority, status;
    public long createdAt, updatedAt, dueAt;
    public int estimatedMinutes, focusedMinutes;
    public Double latitude, longitude;
    public String locationName, photoUri, audioUri;
    public Long reminderAt;
    public boolean deleted;

    public Task() {}
}
```

### User.java

```java
package com.isg.taskflow.core.model;

public class User {
    public String id, fullName, email, role, profilePhotoUri;
    public boolean notificationsEnabled;

    public User() {}
}
```

### FocusSession.java

```java
package com.isg.taskflow.core.model;

public class FocusSession {
    public String id, taskId, userId;
    public long startedAt, endedAt;
    public int durationMinutes;

    public FocusSession() {}
}
```

### Valeurs à respecter

| Champ | Convention commune |
|---|---|
| `id`, `userId` | L’ID utilisateur est le UID Firebase ou `demo-user` en simulation. E1 génère un UUID pour chaque tâche et session dès la création. Conserver le même ID sur les deux bases. |
| `title`, `description`, `category` | Titre obligatoire après suppression des espaces autour, description vide autorisée, catégorie par défaut « Général ». |
| `priority` | `HIGH`, `MEDIUM` par défaut, `LOW`. Afficher Haute, Moyenne, Basse. |
| `status` | `TODO` par défaut, `IN_PROGRESS`, `COMPLETED`. Calculer le retard si l’échéance est passée et le statut différent de `COMPLETED`. |
| Dates | Millisecondes depuis l’époque Unix. Affichage dans le fuseau du téléphone. Échéance obligatoire. Le dépôt initialise `createdAt` et `updatedAt`, puis conserve `createdAt`. |
| Durées | Minutes entières positives ou nulles. Le dépôt met à jour `focusedMinutes` lors de la sauvegarde d’une session. |
| Champs facultatifs | `null` pour rappel, photo, audio, photo de profil ou lieu absents. Les deux coordonnées sont présentes ensemble ou toutes deux nulles. |
| `deleted` | `false` à la création. Une suppression passe à `true` et masque la tâche. |
| `role` | `USER` à l’inscription. `ADMIN` attribué uniquement par une personne autorisée côté serveur. |

## 4. Les six interfaces Java

Créer dans `app/src/main/java/com/isg/taskflow/core/contract/`. Chaque bloc correspond à un fichier distinct. Un **callback** permet à l’écran de recevoir une réponse quand le traitement se termine.

### Callback.java

```java
package com.isg.taskflow.core.contract;

public interface Callback<T> {
    void onSuccess(T result);
    void onError(String code, String message);
}
```

### TaskRepository.java

```java
package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.Task;
import java.util.List;

public interface TaskRepository {
    void getAllTasks(Callback<List<Task>> cb);
    void getTaskById(String taskId, Callback<Task> cb);
    void addTask(Task task, Callback<Task> cb);
    void updateTask(Task task, Callback<Task> cb);
    void deleteTask(String taskId, Callback<Void> cb);
}
```

### FocusRepository.java

```java
package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.FocusSession;
import java.util.List;

public interface FocusRepository {
    void saveSession(FocusSession session, Callback<FocusSession> cb);
    void getSessions(long fromInclusive, long toExclusive, Callback<List<FocusSession>> cb);
}
```

### UserRepository.java

```java
package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.User;

public interface UserRepository {
    void getCurrentUser(Callback<User> cb);
    void updateProfile(String fullName, String profilePhotoUri, boolean notificationsEnabled, Callback<User> cb);
    void signOut(Callback<Void> cb);
}
```

### ReminderService.java

```java
package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.Task;

public interface ReminderService {
    void schedule(Task task, Callback<Void> cb);
    void cancel(String taskId, Callback<Void> cb);
    void notifyFocusEnd(String taskId, Callback<Void> cb);
}
```

### MediaService.java

```java
package com.isg.taskflow.core.contract;

public interface MediaService {
    void takePhoto(Callback<String> cb);
    void startRecording(Callback<Void> cb);
    void stopRecording(Callback<String> cb);
    void playAudio(String uri, Callback<Void> cb);
    void stopPlayback();
    void release();
}
```

### Comportement attendu, en simulation comme en mode réel

- Pour chaque opération avec callback, appeler **une seule fois** `onSuccess` ou `onError` sur le thread principal. Avec `Void`, renvoyer `onSuccess(null)`. Faire les accès disque et réseau en arrière-plan.
- Codes d’erreur communs : `AUTH_REQUIRED`, `FORBIDDEN`, `NOT_FOUND`, `INVALID_INPUT`, `CONFLICT`, `PERMISSION_DENIED`, `CANCELLED`, `IO_ERROR`, `NETWORK_ERROR`. Fournir un message français compréhensible.
- Les dépôts utilisent le compte actif. Aucun compte connecté donne `AUTH_REQUIRED`. Les listes vides donnent un succès avec une liste vide. Toujours filtrer par propriétaire et exclure les tâches supprimées. Renvoyer des copies pour qu’annuler une modification laisse la tâche intacte.
- `addTask` refuse un ID déjà utilisé. `updateTask` et `getTaskById` signalent `NOT_FOUND` si la tâche est absente ou supprimée. Le dépôt conserve le propriétaire et le temps enregistré. L’écran recharge la liste après succès et au retour au premier plan.
- `saveSession` enregistre la session et actualise la tâche dans une transaction locale. Rejouer le même ID ne doit jamais doubler le temps. `getSessions` filtre sur `startedAt`, début inclus et fin exclue. Exclure les pauses. Un test de moins d’une minute peut afficher zéro minute.
- E2 garde les opérations de connexion et d’administration dans ses écrans. E1 appelle `getCurrentUser` pour le tableau de bord. Une mise à jour du profil ne modifie ni rôle ni UID. À la déconnexion, vider les données affichées et annuler les rappels du compte.
- E1 appelle `schedule` après sauvegarde si le rappel est futur, sinon `cancel`. Planifier à nouveau remplace le rappel précédent. Annuler aussi après suppression ou achèvement. Un échec du rappel laisse la tâche enregistrée et affiche un avertissement.
- E2 fournit un service multimédia lié à l’écran. Les résultats photo et audio sont des URI sous forme de chaînes. E1 conserve ces valeurs sur la tâche et appelle `release()` en quittant l’écran. Demander les permissions au moment utile. Un refus laisse les autres fonctions disponibles.

## 5. Comment brancher les deux parties

**E1** crée `core.di.AppContainer` pour choisir les implémentations. Les écrans dépendent uniquement des interfaces. Voici les noms convenus pour les accesseurs statiques de cette classe.

| Appel | Type retourné | E1 en simulation | E2 en mode réel |
|---|---|---|---|
| `AppContainer.tasks()` | `TaskRepository` | `FakeTaskRepository` | `RealTaskRepository` |
| `AppContainer.focus()` | `FocusRepository` | `FakeFocusRepository` | `RealFocusRepository` |
| `AppContainer.users()` | `UserRepository` | `FakeUserRepository` | `RealUserRepository` |
| `AppContainer.reminders()` | `ReminderService` | `FakeReminderService` | `AndroidReminderService` |
| `AppContainer.media(fragment)` | `MediaService` | `FakeMediaService` | `AndroidMediaService` |

Le paramètre `fragment` est un `androidx.fragment.app.Fragment`. Créer le service média dans `onCreate` du fragment et le libérer dans `onDestroy`. Ne pas garder le fragment dans un champ statique.

1. E1 conserve une seule instance des dépôts simulés en mémoire, avec le compte `demo-user`. Les services simulés indiquent clairement leur mode. E2 crée ses implémentations dans des écrans de test indépendants.
2. E1 fournit `ui.main.MainActivity`. E2 fournit `ui.auth.LoginActivity`, `ui.profile.ProfileActivity` et `ui.admin.AdminActivity`. Avant la fusion, chaque branche ne référence que les classes disponibles.
3. Lors de la fusion, E2 configure le démarrage sur `LoginActivity`. Après vérification du compte, ouvrir `MainActivity` pour USER ou `AdminActivity` pour ADMIN. E1 relie le bouton Profil à `ProfileActivity`.
4. Ensemble, remplacer une implémentation à la fois dans `AppContainer`. Commencer par le compte et les tâches. Conserver les simulations uniquement pour les tests.

بالتونسي، جرّبوا أوّل حاجة تزيدوا tâche وتسكّروا التطبيق وتحلّوه من جديد. في الـ Fake عادي تضيع. بعد ما تربطوا Room لازم تلقاوها بنفس الحساب.

## 6. Stockage et synchronisation

**E2** utilise Room comme source locale pour les tâches et sessions. Une sauvegarde réussie confirme l’écriture locale. La confirmation du serveur arrive séparément. E1 peut afficher « Enregistré sur cet appareil » dès le premier succès.

- Enregistrer dans la même transaction la modification et l’opération en attente. WorkManager relance les envois quand le réseau revient. Garder les échecs en attente. Chaque opération reste liée au UID d’origine.
- Chemins Firestore proposés : `users/{uid}`, `users/{uid}/tasks/{taskId}` et `users/{uid}/sessions/{sessionId}`. Appliquer des règles par propriétaire. Interdire la modification du rôle depuis le profil. Aucun mot de passe ou secret serveur dans le dépôt.
- Récupérer aussi les changements distants. Pour la première version, une suppression l’emporte sur une modification. Entre deux modifications, conserver le plus grand `updatedAt`, avec priorité au serveur en cas d’égalité. Cette règle peut perdre une modification si les horloges diffèrent. Ne pas écraser une opération locale encore en attente sans appliquer cette règle.
- Une URI locale ne transfère pas le fichier vers un autre téléphone. Pour la première version, tester les pièces jointes localement et conserver leurs URI sur l’appareil. Ne pas écraser une URI locale lors d’une synchronisation. Décider à deux du stockage distant avant toute activation payante.

## 7. Trois rendez-vous d’intégration

Dans PowerShell, à la racine du dépôt, lancer `.\gradlew.bat assembleDebug` puis ouvrir l’application sur le téléphone. Cocher uniquement après observation du résultat.

### A. Connexion et tâches

- [ ] E1 crée « Réviser Java EE » en mode simulé, modifie la priorité, filtre la liste puis supprime la tâche.
- [ ] E2 vérifie l’inscription et la connexion. Un compte USER ne peut pas se donner le rôle ADMIN.
- [ ] Ensemble, connecter le même écran à Room, créer une tâche, fermer puis rouvrir l’application. Elle reste visible. Un deuxième compte ne la voit pas.

### B. Synchronisation et concentration

- [ ] Hors ligne, ajouter une tâche, en modifier une autre et supprimer une troisième. Au retour du réseau, vérifier les trois résultats dans Firestore puis sur une autre installation. Aucun doublon.
- [ ] Modifier une tâche distante de test et vérifier la mise à jour dans Room. Une tâche supprimée reste absente après redémarrage.
- [ ] Lancer une session courte, mettre en pause, reprendre et tourner le téléphone. Le temps est enregistré une seule fois.
- [ ] Pour quatre tâches du jour dont trois terminées, la ProgressBar indique 75 %. Pour zéro tâche, afficher 0 % et un message adapté.

### C. Bonus et démonstration

- [ ] Enregistrer une position puis ouvrir une carte et partager une tâche par intent implicite. Tester le refus du GPS.
- [ ] Prendre une photo, enregistrer une note vocale et la relire après réouverture.
- [ ] Programmer un rappel, le déplacer puis l’annuler. Vérifier qu’un rappel actif se déclenche une seule fois.
- [ ] Vérifier les préférences et le profil après redémarrage. Montrer le tri et les filtres. Retirer les écrans de test et comptes simulés de la démonstration finale.

## 8. Grille de contrôle du barème

Les points viennent de **Bareme2026.pdf**. Les choix de classes, les branches et la répartition sont des conventions du binôme. Les cases ci-dessus décrivent des tests à réaliser.

| Critère | Points possibles | Démonstration |
|---|---:|---|
| Environnement | 5 | Installation (2), arborescence expliquée (3) |
| Interfaces | 20 | Écrans (10), navigation (5), connexion et inscription (5) |
| Fonctionnalités | 25 | Gestion des tâches (15), rôles (5), stockage local (5) |
| Widgets | 20 | Timer (10), ProgressBar (10) |
| Backend | 20 | Base distante (10), synchronisation (10) |
| Données utilisateur | 10 | Profil et préférences (5), présentation organisée (5) |
| Bonus | 20 | GPS, intents implicites, multimédia et notifications (5 chacun) |

## 9. Message à joindre dans chaque conversation Claude

> Je suis E1 ou E2 selon mon prompt de départ. Lis CONTRACT.md et Bareme2026.pdf avant de coder. Utilise exactement les packages, types et signatures de cette version. Si les fichiers du dépôt diffèrent, indique l’écart avant de proposer un changement commun. Guide-moi une petite étape à la fois, en français simple et en arabe tunisien. Donne le chemin du fichier, le code et un test observable. Attends mon résultat avant de continuer.

